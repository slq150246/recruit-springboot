/*
 * 文件说明：数据库实体：CompanyVerificationAssessment。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、verificationId、companyId、provider、creditCode、riskScore、decision、sampled、reasons、createdAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CompanyVerificationAssessment {
    private Long id;
    private Long verificationId;
    private Long companyId;
    private String provider;
    private String creditCode;
    private Integer riskScore;
    private String decision;
    private Boolean sampled;
    private String reasons;
    private LocalDateTime createdAt;
}
