/*
 * 文件说明：数据库实体：Company。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、name、unifiedSocialCreditCode、companyType、industry、industries、size、city、address、website、logoUrl、description、verifiedStatus、verifiedAt、archivedAt、createdByUserId、createdAt、updatedAt。
 * 主要公开能力：getVerifiedExpiresAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Company {
    private Long id;
    private String name;
    private String unifiedSocialCreditCode;
    private String companyType;
    private String industry;
    private String industries;
    private String size;
    private String city;
    private String address;
    private String website;
    private String logoUrl;
    private String description;
    private String verifiedStatus;
    private LocalDateTime verifiedAt;
    private LocalDateTime archivedAt;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public LocalDateTime getVerifiedExpiresAt() {
        return verifiedAt == null ? null : verifiedAt.plusYears(1);
    }
}
