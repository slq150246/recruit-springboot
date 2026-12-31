/*
 * 文件说明：密码强度规则和校验。
 * 主要公开能力：requireStrong。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.common;

public final class PasswordPolicy {

    private PasswordPolicy() {
    }

    // 方法说明：requireStrong：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public static void requireStrong(String password) {
        if (password == null || password.length() < 8
                || !password.matches(".*[A-Za-z].*")
                || !password.matches(".*\\d.*")) {
            throw BizException.badRequest("密码至少 8 位，且必须同时包含字母和数字");
        }
    }
}
