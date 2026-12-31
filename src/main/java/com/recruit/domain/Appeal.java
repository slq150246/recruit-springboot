/*
 * 文件说明：数据库实体：Appeal。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、penaltyId、violationId、companyId、appellantUserId、reason、evidence、status、resolvedBy、resolutionNote、createdAt、resolvedAt、updatedAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Appeal {
    private Long id;
    private Long penaltyId;
    private Long violationId;
    private Long companyId;
    private Long appellantUserId;
    private String reason;
    private String evidence;
    private String status;
    private Long resolvedBy;
    private String resolutionNote;
    private LocalDateTime createdAt;
    private LocalDateTime resolvedAt;
    private LocalDateTime updatedAt;
}
