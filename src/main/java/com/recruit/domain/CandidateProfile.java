/*
 * 文件说明：数据库实体：CandidateProfile。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、userId、realName、currentCity、education、major、workYears、currentTitle、currentCompany、jobIntent、skills、resumeFileId、resumeText、resumeJson、resumeVisibility、consentAiAt、consentSearchAt、completeness、lastActiveAt、createdAt、updatedAt、resumeFileName。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class CandidateProfile {
    private Long id;
    private Long userId;
    private String realName;
    private String currentCity;
    private String education;
    private String major;
    private BigDecimal workYears;
    private String currentTitle;
    private String currentCompany;
    private String jobIntent;
    private String skills;
    private Long resumeFileId;
    private String resumeText;
    private String resumeJson;
    private String resumeVisibility;
    private LocalDateTime consentAiAt;
    private LocalDateTime consentSearchAt;
    private Integer completeness;
    private LocalDateTime lastActiveAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String resumeFileName;
}
