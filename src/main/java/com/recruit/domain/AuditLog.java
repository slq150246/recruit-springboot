/*
 * 文件说明：数据库实体：AuditLog。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、actorUserId、actorType、action、targetType、targetId、detail、ip、traceId、createdAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AuditLog {
    private Long id;
    private Long actorUserId;
    private String actorType;
    private String action;
    private String targetType;
    private Long targetId;
    private String detail;
    private String ip;
    private String traceId;
    private LocalDateTime createdAt;
}
