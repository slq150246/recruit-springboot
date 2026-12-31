/*
 * 文件说明：数据库实体：CompanyInvite。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、companyId、code、createdByUserId、status、expiresAt、usedByUserId、usedAt、createdAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CompanyInvite {
    private Long id;
    private Long companyId;
    private String code;
    private Long createdByUserId;
    private String status;
    private LocalDateTime expiresAt;
    private Long usedByUserId;
    private LocalDateTime usedAt;
    private LocalDateTime createdAt;
}
