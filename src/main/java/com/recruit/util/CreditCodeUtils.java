/*
 * 文件说明：统一社会信用代码格式与校验位工具。
 * 主要公开能力：isValid。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.util;

import java.util.Locale;

public final class CreditCodeUtils {

    private static final String CHARSET = "0123456789ABCDEFGHJKLMNPQRTUWXY";
    private static final int[] WEIGHTS = {1, 3, 9, 27, 19, 26, 16, 17, 20, 29, 25, 13, 8, 24, 10, 30, 28};

    private CreditCodeUtils() {
    }

    // 方法说明：isValid：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static boolean isValid(String code) {
        if (code == null) {
            return false;
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() != 18) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 17; i++) {
            int value = CHARSET.indexOf(normalized.charAt(i));
            if (value < 0) {
                return false;
            }
            sum += value * WEIGHTS[i];
        }
        int remainder = sum % 31;
        int checkValue = (31 - remainder) % 31;
        char expected = CHARSET.charAt(checkValue);
        return expected == normalized.charAt(17);
    }
}
