/*
 * 文件说明：登录失败限流：用 Redis 记录失败次数和时间窗口，达到阈值后锁定。
 * 主要公开能力：assertNotLocked、recordFailure、reset。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Slf4j
@Service
public class LoginAttemptService {

    private static final String PREFIX = "login:fail:";
    private static final int MAX_FAILURES = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);

    private final StringRedisTemplate redisTemplate;

    public LoginAttemptService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    // 方法说明：assertNotLocked：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public void assertNotLocked(String phone) {
        try {
            String value = redisTemplate.opsForValue().get(PREFIX + phone);
            if (value != null && Integer.parseInt(value) >= MAX_FAILURES) {
                throw new BizException(429, 42901, "登录失败次数过多，请 15 分钟后再试");
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Redis login-attempt check unavailable: {}", e.getMessage());
        }
    }

    // 方法说明：recordFailure：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void recordFailure(String phone) {
        try {
            String key = PREFIX + phone;
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1) {
                redisTemplate.expire(key, WINDOW);
            }
        } catch (Exception e) {
            log.warn("Redis login-attempt increment unavailable: {}", e.getMessage());
        }
    }

    // 方法说明：reset：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void reset(String phone) {
        try {
            redisTemplate.delete(PREFIX + phone);
        } catch (Exception e) {
            log.warn("Redis login-attempt reset unavailable: {}", e.getMessage());
        }
    }
}
