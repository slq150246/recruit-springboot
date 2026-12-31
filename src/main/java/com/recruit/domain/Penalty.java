/*
 * 文件说明：数据库实体：Penalty。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、subjectType、subjectId、companyId、violationId、penaltyType、durationDays、startAt、endAt、status、reason、createdBy、revokedBy、revokedAt、createdAt、updatedAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Penalty {
    private Long id;
    private String subjectType;
    private Long subjectId;
    private Long companyId;
    private Long violationId;
    private String penaltyType;
    private Integer durationDays;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private String status;
    private String reason;
    private Long createdBy;
    private Long revokedBy;
    private LocalDateTime revokedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
