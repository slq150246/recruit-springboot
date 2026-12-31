/*
 * 文件说明：数据库实体：CandidatePreference。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、candidateId、expectedTitles、expectedIndustries、cities、salaryMin、salaryMax、workModes、acceptOutsourcing、acceptDispatch、acceptHeadhunter、excludeCompanyIds、createdAt、updatedAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CandidatePreference {
    private Long id;
    private Long candidateId;
    private String expectedTitles;
    private String expectedIndustries;
    private String cities;
    private Integer salaryMin;
    private Integer salaryMax;
    private String workModes;
    private Boolean acceptOutsourcing;
    private Boolean acceptDispatch;
    private Boolean acceptHeadhunter;
    private String excludeCompanyIds;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
