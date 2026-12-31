/*
 * 文件说明：推荐活跃度衰减工具：按 3/7/15/30 天阈值计算权重，超过 30 天隐藏。
 * 主要公开能力：evaluate。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.util;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Four-step recommendation decay shared by job and candidate recommendations.
 * 0-3 days: full weight; 4-7: 90%; 8-15: 75%; 16-30: 55%; over 30: hidden.
 */
public final class ActivityDecay {

    public record Result(double factor, int days, boolean hidden) {
    }

    private ActivityDecay() {
    }

    // 方法说明：evaluate：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static Result evaluate(LocalDateTime lastActiveAt, LocalDateTime now) {
        if (lastActiveAt == null) {
            return new Result(0, Integer.MAX_VALUE, true);
        }
        long days = Math.max(0, Duration.between(lastActiveAt, now).toDays());
        if (days <= 3) {
            return new Result(1.0, (int) days, false);
        }
        if (days <= 7) {
            return new Result(0.9, (int) days, false);
        }
        if (days <= 15) {
            return new Result(0.75, (int) days, false);
        }
        if (days <= 30) {
            return new Result(0.55, (int) days, false);
        }
        return new Result(0, (int) days, true);
    }
}
