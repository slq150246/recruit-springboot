/*
 * 文件说明：数据库实体：JobJdCheck。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、jobId、contentHash、status、source、result、declaredConflict、blockingCount、errorMessage、requestedByUserId、createdAt、startedAt、finishedAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class JobJdCheck {
    private Long id;
    private Long jobId;
    private String contentHash;
    private String status;
    private String source;
    private String result;
    private Boolean declaredConflict;
    private Integer blockingCount;
    private String errorMessage;
    private Long requestedByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
}
