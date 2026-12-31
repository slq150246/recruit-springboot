/*
 * 文件说明：数据库实体：Job。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、companyId、recruiterId、title、positionName、description、responsibilities、requirements、skills、industry、city、district、address、workMode、employmentType、declarationStatus、contractSigner、clientName、workSiteType、salaryMin、salaryMax、salaryMonths、headcount、education、experienceMin、experienceMax、benefits、lifecycleStatus、moderationStatus、activityLevel、lastEffectiveActionAt、lastRenewedAt、expiresAt、publishedAt、closedAt、applications30d、handledApplications30d、interviews30d、replyRate30d、oldestUnhandledApplicationAt、duplicateGroupId、searchText、embeddingVersion、createdAt、updatedAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class Job {
    private Long id;
    private Long companyId;
    private Long recruiterId;
    private String title;
    private String positionName;
    private String description;
    private String responsibilities;
    private String requirements;
    private String skills;
    private String industry;
    private String city;
    private String district;
    private String address;
    private String workMode;
    private String employmentType;
    private String declarationStatus;
    private String contractSigner;
    private String clientName;
    private String workSiteType;
    private Integer salaryMin;
    private Integer salaryMax;
    private Integer salaryMonths;
    private Integer headcount;
    private String education;
    private Integer experienceMin;
    private Integer experienceMax;
    private String benefits;
    private String lifecycleStatus;
    private String moderationStatus;
    private String activityLevel;
    private LocalDateTime lastEffectiveActionAt;
    private LocalDateTime lastRenewedAt;
    private LocalDateTime expiresAt;
    private LocalDateTime publishedAt;
    private LocalDateTime closedAt;
    private Integer applications30d;
    private Integer handledApplications30d;
    private Integer interviews30d;
    private BigDecimal replyRate30d;
    private LocalDateTime oldestUnhandledApplicationAt;
    private Long duplicateGroupId;
    private String searchText;
    private String embeddingVersion;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
