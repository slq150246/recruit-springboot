/*
 * 文件说明：数据库实体：CompanyVerification。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、companyId、submittedByUserId、businessLicenseFileId、businessLicenseName、authorizationFileId、authorizationName、note、status、reviewerUserId、reviewNote、submittedAt、reviewedAt、createdAt、updatedAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CompanyVerification {
    private Long id;
    private Long companyId;
    private Long submittedByUserId;
    private Long businessLicenseFileId;
    private String businessLicenseName;
    private Long authorizationFileId;
    private String authorizationName;
    private String note;
    private String status;
    private Long reviewerUserId;
    private String reviewNote;
    private LocalDateTime submittedAt;
    private LocalDateTime reviewedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
