/*
 * 文件说明：数据库实体：JobReport。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、reporterUserId、targetType、targetId、jobId、reasonType、description、jobSnapshot、status、aiConfidence、aiResult、autoActioned、humanReviewRequired、assignedReviewerId、resolutionAction、resolutionNote、resolvedBy、resolvedAt、secondReviewerId、secondReviewedAt、secondReviewNote、pendingViolationType、mergedIntoReportId、createdAt、updatedAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class JobReport {
    private Long id;
    private Long reporterUserId;
    private String targetType;
    private Long targetId;
    private Long jobId;
    private String reasonType;
    private String description;
    private String jobSnapshot;
    private String status;
    private BigDecimal aiConfidence;
    private String aiResult;
    private Boolean autoActioned;
    private Boolean humanReviewRequired;
    private Long assignedReviewerId;
    private String resolutionAction;
    private String resolutionNote;
    private Long resolvedBy;
    private LocalDateTime resolvedAt;
    private Long secondReviewerId;
    private LocalDateTime secondReviewedAt;
    private String secondReviewNote;
    private String pendingViolationType;
    private Long mergedIntoReportId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
