/*
 * 文件说明：当前登录用户上下文工具类。
 * 主要公开能力：currentOrNull、current、hasRole。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.security;

import com.recruit.common.BizException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    // 方法说明：currentOrNull：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static AuthUser currentOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthUser user) {
            return user;
        }
        return null;
    }

    // 方法说明：current：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static AuthUser current() {
        AuthUser user = currentOrNull();
        if (user == null) {
            throw BizException.unauthorized("请先登录");
        }
        return user;
    }

    // 方法说明：hasRole：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static boolean hasRole(String role) {
        AuthUser user = currentOrNull();
        return user != null && role.equals(user.role());
    }
}
