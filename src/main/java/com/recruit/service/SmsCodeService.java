/*
 * 文件说明：短信验证码：开发模式返回 devCode，生产支持阿里云/webhook，并处理 TTL 和发送冷却。
 * 主要公开能力：send、verify。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.common.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

@Slf4j
@Service
public class SmsCodeService {

    private static final Set<String> PURPOSES = Set.of("REGISTER", "RESET_PASSWORD", "DELETE_ACCOUNT");
    private static final String CODE_PREFIX = "sms:code:";
    private static final String COOLDOWN_PREFIX = "sms:cooldown:";
    private final SecureRandom random = new SecureRandom();

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final boolean devMode;
    private final String provider;
    private final String webhookUrl;
    private final String webhookToken;
    private final String aliyunAccessKeyId;
    private final String aliyunAccessKeySecret;
    private final String aliyunSignName;
    private final String aliyunTemplateCode;
    private final String aliyunRegionId;
    private final String aliyunEndpoint;
    private final long ttlSeconds;
    private final long cooldownSeconds;

    public SmsCodeService(StringRedisTemplate redisTemplate, ObjectMapper objectMapper,
                          @Value("${app.sms.dev-mode:true}") boolean devMode,
                          @Value("${app.sms.provider:}") String provider,
                          @Value("${app.sms.webhook-url:}") String webhookUrl,
                          @Value("${app.sms.webhook-token:}") String webhookToken,
                          @Value("${app.sms.aliyun.access-key-id:}") String aliyunAccessKeyId,
                          @Value("${app.sms.aliyun.access-key-secret:}") String aliyunAccessKeySecret,
                          @Value("${app.sms.aliyun.sign-name:}") String aliyunSignName,
                          @Value("${app.sms.aliyun.template-code:}") String aliyunTemplateCode,
                          @Value("${app.sms.aliyun.region-id:cn-hangzhou}") String aliyunRegionId,
                          @Value("${app.sms.aliyun.endpoint:https://dysmsapi.aliyuncs.com}") String aliyunEndpoint,
                          @Value("${app.sms.code-ttl-seconds:300}") long ttlSeconds,
                          @Value("${app.sms.cooldown-seconds:60}") long cooldownSeconds) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.devMode = devMode;
        this.provider = provider == null ? "" : provider.trim().toLowerCase();
        this.webhookUrl = webhookUrl == null ? "" : webhookUrl.trim();
        this.webhookToken = webhookToken == null ? "" : webhookToken.trim();
        this.aliyunAccessKeyId = aliyunAccessKeyId == null ? "" : aliyunAccessKeyId.trim();
        this.aliyunAccessKeySecret = aliyunAccessKeySecret == null ? "" : aliyunAccessKeySecret.trim();
        this.aliyunSignName = aliyunSignName == null ? "" : aliyunSignName.trim();
        this.aliyunTemplateCode = aliyunTemplateCode == null ? "" : aliyunTemplateCode.trim();
        this.aliyunRegionId = aliyunRegionId == null || aliyunRegionId.isBlank() ? "cn-hangzhou" : aliyunRegionId.trim();
        this.aliyunEndpoint = (aliyunEndpoint == null || aliyunEndpoint.isBlank()
                ? "https://dysmsapi.aliyuncs.com" : aliyunEndpoint.trim()).replaceAll("/+$", "");
        this.ttlSeconds = ttlSeconds;
        this.cooldownSeconds = cooldownSeconds;
    }

    // 方法说明：发送消息：写入消息、更新会话/通知，并维护相关活跃时间。
    public Map<String, Object> send(String phone, String purpose) {
        String normalizedPurpose = normalizePurpose(purpose);
        if (phone == null || !phone.matches("^1\\d{10}$")) {
            throw BizException.badRequest("请输入正确的 11 位手机号");
        }
        if (!devMode && !providerConfigured()) {
            throw new BizException(503, 50302, "短信服务未配置");
        }
        String cooldownKey = COOLDOWN_PREFIX + normalizedPurpose + ":" + phone;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(cooldownKey))) {
            throw new BizException(429, 42902, "验证码发送过于频繁，请稍后再试");
        }
        String code = String.format("%06d", random.nextInt(1_000_000));
        redisTemplate.opsForValue().set(CODE_PREFIX + normalizedPurpose + ":" + phone, code,
                Duration.ofSeconds(ttlSeconds));
        redisTemplate.opsForValue().set(cooldownKey, "1", Duration.ofSeconds(cooldownSeconds));
        try {
            deliver(phone, normalizedPurpose, code);
        } catch (RuntimeException e) {
            redisTemplate.delete(CODE_PREFIX + normalizedPurpose + ":" + phone);
            redisTemplate.delete(cooldownKey);
            throw e;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("expiresIn", ttlSeconds);
        result.put("cooldownSeconds", cooldownSeconds);
        if (devMode) {
            result.put("devCode", code);
            log.info("SMS dev-mode code for {} {}: {}", phone, normalizedPurpose, code);
        }
        return result;
    }

    // 方法说明：verify：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public void verify(String phone, String purpose, String code) {
        String normalizedPurpose = normalizePurpose(purpose);
        if (code == null || code.isBlank()) {
            throw BizException.badRequest("请输入短信验证码");
        }
        String key = CODE_PREFIX + normalizedPurpose + ":" + phone;
        String expected = redisTemplate.opsForValue().get(key);
        if (expected == null || !expected.equals(code.trim())) {
            throw BizException.badRequest("验证码错误或已过期");
        }
        redisTemplate.delete(key);
    }

    private String normalizePurpose(String purpose) {
        String normalized = purpose == null ? "REGISTER" : purpose.trim().toUpperCase();
        if (!PURPOSES.contains(normalized)) {
            throw BizException.badRequest("不支持的验证码用途");
        }
        return normalized;
    }

    private boolean aliyunConfigured() {
        return !aliyunAccessKeyId.isBlank() && !aliyunAccessKeySecret.isBlank()
                && !aliyunSignName.isBlank() && !aliyunTemplateCode.isBlank();
    }

    private boolean useAliyun() {
        if ("aliyun".equals(provider)) {
            return true;
        }
        return provider.isBlank() && aliyunConfigured();
    }

    private boolean useWebhook() {
        if ("webhook".equals(provider)) {
            return true;
        }
        return provider.isBlank() && !useAliyun() && !webhookUrl.isBlank();
    }

    private boolean providerConfigured() {
        if (useAliyun()) {
            return aliyunConfigured();
        }
        if (useWebhook()) {
            return !webhookUrl.isBlank();
        }
        return false;
    }

    private void deliver(String phone, String purpose, String code) {
        if (devMode) {
            return;
        }
        if (useAliyun()) {
            deliverAliyun(phone, code);
            return;
        }
        if (useWebhook()) {
            deliverWebhook(phone, purpose, code);
            return;
        }
        throw new BizException(503, 50302, "短信服务未配置");
    }

    private void deliverWebhook(String phone, String purpose, String code) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("phone", phone);
            payload.put("purpose", purpose);
            payload.put("code", code);
            RestClient.create().post()
                    .uri(webhookUrl)
                    .headers(headers -> {
                        if (!webhookToken.isBlank()) {
                            headers.setBearerAuth(webhookToken);
                        }
                    })
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("SMS webhook failed for {}: {}", phone, e.getMessage());
            throw new BizException(502, 50202, "短信发送失败，请稍后重试");
        }
    }

    private void deliverAliyun(String phone, String code) {
        try {
            Map<String, String> params = new TreeMap<>();
            params.put("Action", "SendSms");
            params.put("Version", "2017-05-25");
            params.put("Format", "JSON");
            params.put("AccessKeyId", aliyunAccessKeyId);
            params.put("SignatureMethod", "HMAC-SHA1");
            params.put("SignatureVersion", "1.0");
            params.put("SignatureNonce", UUID.randomUUID().toString());
            params.put("Timestamp", DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
                    .withZone(ZoneOffset.UTC).format(Instant.now()));
            params.put("RegionId", aliyunRegionId);
            params.put("PhoneNumbers", phone);
            params.put("SignName", aliyunSignName);
            params.put("TemplateCode", aliyunTemplateCode);
            params.put("TemplateParam", objectMapper.writeValueAsString(Map.of("code", code)));

            String canonical = params.entrySet().stream()
                    .map(entry -> percentEncode(entry.getKey()) + "=" + percentEncode(entry.getValue()))
                    .reduce((left, right) -> left + "&" + right).orElse("");
            String stringToSign = "GET&%2F&" + percentEncode(canonical);
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec((aliyunAccessKeySecret + "&").getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            String signature = Base64.getEncoder().encodeToString(mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8)));
            String query = canonical + "&Signature=" + percentEncode(signature);
            String response = RestClient.create().get()
                    .uri(URI.create(aliyunEndpoint + "/?" + query))
                    .retrieve().body(String.class);
            JsonNode node = objectMapper.readTree(response == null ? "{}" : response);
            if (!"OK".equals(node.path("Code").asText())) {
                String message = node.path("Message").asText("unknown error");
                log.warn("Aliyun SMS failed for {}: {} {}", phone, node.path("Code").asText(), message);
                throw new BizException(502, 50202, "短信发送失败，请稍后重试");
            }
            log.info("Aliyun SMS sent for {}, BizId={}", phone, node.path("BizId").asText());
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Aliyun SMS failed for {}: {}", phone, e.getMessage());
            throw new BizException(502, 50202, "短信发送失败，请稍后重试");
        }
    }

    private String percentEncode(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8)
                    .replace("+", "%20")
                    .replace("*", "%2A")
                    .replace("%7E", "~");
        } catch (Exception e) {
            throw new IllegalStateException("SMS parameter encoding failed", e);
        }
    }
}
