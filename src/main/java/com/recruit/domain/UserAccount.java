/*
 * 文件说明：数据库实体：UserAccount。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、phone、email、passwordHash、nickname、avatarUrl、userType、auditorPermissions、status、lastLoginAt、createdAt、updatedAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UserAccount {
    private Long id;
    private String phone;
    private String email;
    private String passwordHash;
    private String nickname;
    private String avatarUrl;
    private String userType;
    private String auditorPermissions;
    private String status;
    private LocalDateTime lastLoginAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
