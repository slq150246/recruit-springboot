/*
 * 文件说明：审计日志服务：记录操作人、动作、对象与请求上下文，供后台追溯。
 * 主要公开能力：listRecent、log。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.common.BizException;
import com.recruit.common.PageResp;
import com.recruit.domain.AuditLog;
import com.recruit.mapper.AuditMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class AuditService {

    private final AuditMapper auditMapper;
    private final ObjectMapper objectMapper;

    public AuditService(AuditMapper auditMapper, ObjectMapper objectMapper) {
        this.auditMapper = auditMapper;
        this.objectMapper = objectMapper;
    }

    // 方法说明：listRecent：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public PageResp<Map<String, Object>> listRecent(String action, String targetType, Long targetId,
                                                    String actorKeyword, String detailKeyword,
                                                    int page, int size) {
        int p = Math.max(1, Math.min(page, 1_000_000));
        int s = Math.min(Math.max(size, 1), 100);
        String safeAction = action == null || action.isBlank() ? null : action.trim().toUpperCase();
        String safeTargetType = targetType == null || targetType.isBlank() ? null : targetType.trim().toUpperCase();
        String safeActor = normalizeKeyword(actorKeyword);
        String safeDetail = normalizeKeyword(detailKeyword);
        long total = auditMapper.countRecent(safeAction, safeTargetType, targetId, safeActor, safeDetail);
        List<Map<String, Object>> items = auditMapper.listRecent(safeAction, safeTargetType, targetId,
                safeActor, safeDetail, (p - 1) * s, s);
        return PageResp.of(items, p, s, total);
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String value = keyword.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > 100) {
            throw BizException.badRequest("搜索关键词不能超过 100 个字符");
        }
        return value;
    }

    // 方法说明：log：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void log(Long actorUserId, String actorType, String action, String targetType,
                    Long targetId, Object detail) {
        try {
            AuditLog audit = new AuditLog();
            audit.setActorUserId(actorUserId);
            audit.setActorType(actorType == null ? "SYSTEM" : actorType);
            audit.setAction(action);
            audit.setTargetType(targetType);
            audit.setTargetId(targetId);
            if (detail != null) {
                audit.setDetail(objectMapper.writeValueAsString(detail));
            }
            auditMapper.insertAudit(audit);
        } catch (Exception e) {
            log.warn("Audit log failed: action={}, target={}:{}", action, targetType, targetId, e);
        }
    }
}
