/*
 * 文件说明：AI 客户端：封装 Ollama 与 OpenAI/DeepSeek 兼容接口，统一 JSON 输出、视觉输入和按任务覆盖的推理参数。
 * 主要公开能力：getProvider、getModel、defaults、chatJson、chatVisionJson。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class AiClient {

    private final RestClient aiRestClient;
    private final ObjectMapper objectMapper;
    private final String provider;
    private final String model;
    private final String apiKey;
    private final boolean think;
    private final int numCtx;
    private final int numPredict;
    private final double repeatPenalty;
    private final int repeatLastN;

    public AiClient(@Qualifier("aiRestClient") RestClient aiRestClient,
                    ObjectMapper objectMapper,
                    @Value("${app.ai.provider:ollama}") String provider,
                    @Value("${app.ai.model}") String model,
                    @Value("${app.ai.api-key:}") String apiKey,
                    @Value("${app.ai.think:false}") boolean think,
                    @Value("${app.ai.num-ctx:262144}") int numCtx,
                    @Value("${app.ai.num-predict:4096}") int numPredict,
                    @Value("${app.ai.repeat-penalty:1.1}") double repeatPenalty,
                    @Value("${app.ai.repeat-last-n:1024}") int repeatLastN) {
        this.aiRestClient = aiRestClient;
        this.objectMapper = objectMapper;
        this.provider = provider;
        this.model = model;
        this.apiKey = apiKey;
        this.think = think;
        this.numCtx = numCtx;
        this.numPredict = numPredict;
        this.repeatPenalty = repeatPenalty;
        this.repeatLastN = repeatLastN;
    }

    // 方法说明：getProvider：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public String getProvider() {
        return provider;
    }

    // 方法说明：getModel：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public String getModel() {
        return model;
    }

    /**
     * Ask the configured model for a JSON object. Supports Ollama's /api/chat and
     * OpenAI-compatible /chat/completions. The returned content is stripped of
     * markdown code fences.
     */
    /**
     * Per-call overrides. Long resume extraction needs a large output budget,
     * while compliance checks are short and are more stable with a smaller
     * output budget. Keep those policies independent instead of changing the
     * global workspace for every AI task.
     */
    public record AiOptions(Integer numPredict, Double repeatPenalty) {
        // 方法说明：defaults：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
        public static AiOptions defaults() {
            return new AiOptions(null, null);
        }
    }

    // 方法说明：chatJson：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public String chatJson(String systemPrompt, String userPrompt) {
        return chatJson(systemPrompt, userPrompt, AiOptions.defaults());
    }

    // 方法说明：chatJson：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public String chatJson(String systemPrompt, String userPrompt, AiOptions options) {
        if ("ollama".equalsIgnoreCase(provider)) {
            return callOllama(systemPrompt, userPrompt, List.of(), options);
        }
        return callOpenAiCompatible(systemPrompt, userPrompt, true, options);
    }

    // 方法说明：chatVisionJson：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public String chatVisionJson(String systemPrompt, String userPrompt, List<byte[]> images) {
        return chatVisionJson(systemPrompt, userPrompt, images, AiOptions.defaults());
    }

    // 方法说明：chatVisionJson：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public String chatVisionJson(String systemPrompt, String userPrompt, List<byte[]> images, AiOptions options) {
        if (!"ollama".equalsIgnoreCase(provider)) {
            throw new IllegalStateException("当前 AI 提供方不支持视觉解析，请切换到本地 Ollama 视觉模型");
        }
        return callOllama(systemPrompt, userPrompt, images == null ? List.of() : images, options);
    }

    private String callOllama(String systemPrompt, String userPrompt, List<byte[]> images, AiOptions aiOptions) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", ollamaMessages(systemPrompt, userPrompt, images));
        body.put("stream", false);
        body.put("format", "json");
        body.put("think", think);
        int effectivePredict = aiOptions != null && aiOptions.numPredict() != null
                ? aiOptions.numPredict() : numPredict;
        double effectiveRepeatPenalty = aiOptions != null && aiOptions.repeatPenalty() != null
                ? aiOptions.repeatPenalty() : repeatPenalty;
        Map<String, Object> ollamaOptions = new LinkedHashMap<>();
        ollamaOptions.put("temperature", 0.1);
        ollamaOptions.put("top_p", 0.9);
        ollamaOptions.put("repeat_penalty", effectiveRepeatPenalty);
        ollamaOptions.put("repeat_last_n", repeatLastN);
        ollamaOptions.put("num_ctx", numCtx);
        ollamaOptions.put("num_predict", effectivePredict);
        body.put("options", ollamaOptions);

        String raw = aiRestClient.post()
                .uri("/api/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
        try {
            JsonNode root = objectMapper.readTree(raw == null ? "{}" : raw);
            String content = root.path("message").path("content").asText("");
            if (content.isBlank()) {
                throw new IllegalStateException("Ollama returned empty content: " + raw);
            }
            return cleanJson(content);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("无法解析 Ollama 响应", e);
        }
    }

    private String callOpenAiCompatible(String systemPrompt, String userPrompt, boolean jsonMode,
                                        AiOptions aiOptions) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", messages(systemPrompt, userPrompt));
        body.put("temperature", 0);
        int effectivePredict = aiOptions != null && aiOptions.numPredict() != null
                ? aiOptions.numPredict() : numPredict;
        body.put("max_tokens", effectivePredict);
        if (jsonMode) {
            body.put("response_format", Map.of("type", "json_object"));
        }
        try {
            String raw = aiRestClient.post()
                    .uri("/chat/completions")
                    .headers(headers -> {
                        if (apiKey != null && !apiKey.isBlank()) {
                            headers.setBearerAuth(apiKey);
                        }
                    })
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            return parseOpenAiContent(raw);
        } catch (RestClientResponseException e) {
            if (jsonMode && e.getStatusCode().value() == 400) {
                return callOpenAiCompatible(systemPrompt, userPrompt, false, aiOptions);
            }
            throw e;
        }
    }

    private String parseOpenAiContent(String raw) {
        try {
            JsonNode root = objectMapper.readTree(raw == null ? "{}" : raw);
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            if (content.isBlank()) {
                throw new IllegalStateException("API returned empty content: " + raw);
            }
            return cleanJson(content);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("无法解析 API 响应", e);
        }
    }

    private List<Map<String, String>> messages(String systemPrompt, String userPrompt) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.add(Map.of("role", "user", "content", userPrompt));
        return messages;
    }

    private List<Map<String, Object>> ollamaMessages(String systemPrompt, String userPrompt, List<byte[]> images) {
        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("role", "user");
        user.put("content", userPrompt);
        if (images != null && !images.isEmpty()) {
            user.put("images", images.stream().map(img -> Base64.getEncoder().encodeToString(img)).toList());
        }
        messages.add(user);
        return messages;
    }

    private String cleanJson(String content) {
        String cleaned = content.trim();
        if (cleaned.startsWith("```")) {
            int firstNewline = cleaned.indexOf('\n');
            if (firstNewline >= 0) {
                cleaned = cleaned.substring(firstNewline + 1);
            }
            if (cleaned.endsWith("```")) {
                cleaned = cleaned.substring(0, cleaned.length() - 3).trim();
            }
        }
        return cleaned;
    }
}
