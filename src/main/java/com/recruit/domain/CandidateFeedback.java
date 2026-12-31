/*
 * 文件说明：数据库实体：CandidateFeedback。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、candidateId、jobId、feedbackType、reasonCodes、comment、createdAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CandidateFeedback {
    private Long id;
    private Long candidateId;
    private Long jobId;
    private String feedbackType;
    private String reasonCodes;
    private String comment;
    private LocalDateTime createdAt;
}
