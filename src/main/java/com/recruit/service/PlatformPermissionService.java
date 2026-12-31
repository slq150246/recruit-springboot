/*
 * 文件说明：平台管理员/审核员权限服务：审核员模块权限、账号管理前置校验和会话失效控制。
 * 主要公开能力：permissions、has、normalize、serialize、parse。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import com.recruit.domain.UserAccount;
import com.recruit.mapper.UserMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class PlatformPermissionService {

    public static final String REPORTS = "REPORTS";
    public static final String APPEALS = "APPEALS";
    public static final String COMPANIES = "COMPANIES";
    public static final String JD_CHECKS = "JD_CHECKS";
    public static final String AUDIT_LOGS = "AUDIT_LOGS";

    public static final List<String> ALL = List.of(REPORTS, APPEALS, COMPANIES, JD_CHECKS, AUDIT_LOGS);
    private static final Set<String> VALID = Set.copyOf(ALL);

    private final UserMapper userMapper;

    public PlatformPermissionService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    // 方法说明：permissions：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public List<String> permissions(UserAccount user) {
        if (user == null) {
            return List.of();
        }
        if ("ADMIN".equals(user.getUserType())) {
            return ALL;
        }
        if (!"AUDITOR".equals(user.getUserType())) {
            return List.of();
        }
        return parse(user.getAuditorPermissions());
    }

    // 方法说明：has：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public boolean has(Long userId, String module) {
        UserAccount user = userMapper.findUserById(userId);
        if (user == null || !"ACTIVE".equals(user.getStatus())) {
            return false;
        }
        if ("ADMIN".equals(user.getUserType())) {
            return true;
        }
        return permissions(user).contains(module);
    }

    // 方法说明：normalize：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public List<String> normalize(List<String> requested) {
        if (requested == null) {
            return ALL;
        }
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String value : requested) {
            if (value == null || value.isBlank()) {
                continue;
            }
            String module = value.trim().toUpperCase();
            if (!VALID.contains(module)) {
                throw BizException.badRequest("不支持的审核权限");
            }
            result.add(module);
        }
        if (result.isEmpty()) {
            throw BizException.badRequest("审核员至少需要分配一个权限模块");
        }
        return new ArrayList<>(result);
    }

    // 方法说明：serialize：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public String serialize(List<String> permissions) {
        return String.join(",", permissions);
    }

    // 方法说明：parse：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public List<String> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String part : raw.split(",")) {
            String module = part.trim().toUpperCase();
            if (VALID.contains(module)) {
                result.add(module);
            }
        }
        return result;
    }
}
