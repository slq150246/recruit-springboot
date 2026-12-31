/*
 * 文件说明：数据库实体：JobInterview。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、applicationId、jobId、candidateId、companyId、recruiterId、roundNo、scheduledAt、durationMin、locationType、location、status、note、createdByUserId、confirmedAt、createdAt、updatedAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class JobInterview {
    private Long id;
    private Long applicationId;
    private Long jobId;
    private Long candidateId;
    private Long companyId;
    private Long recruiterId;
    private Integer roundNo;
    private LocalDateTime scheduledAt;
    private Integer durationMin;
    private String locationType;
    private String location;
    private String status;
    private String note;
    private Long createdByUserId;
    private LocalDateTime confirmedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
