/*
 * 文件说明：数据库实体：Violation。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、companyId、jobId、reportId、violationType、description、status、confirmedBy、confirmedAt、revokedBy、revokedAt、createdAt、updatedAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Violation {
    private Long id;
    private Long companyId;
    private Long jobId;
    private Long reportId;
    private String violationType;
    private String description;
    private String status;
    private Long confirmedBy;
    private LocalDateTime confirmedAt;
    private Long revokedBy;
    private LocalDateTime revokedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
