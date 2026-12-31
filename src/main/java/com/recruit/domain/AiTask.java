/*
 * 文件说明：数据库实体：AiTask。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、taskType、subjectType、subjectId、status、model、promptVersion、inputHash、result、confidence、errorMessage、promptTokens、completionTokens、latencyMs、createdAt、finishedAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class AiTask {
    private Long id;
    private String taskType;
    private String subjectType;
    private Long subjectId;
    private String status;
    private String model;
    private String promptVersion;
    private String inputHash;
    private String result;
    private BigDecimal confidence;
    private String errorMessage;
    private Integer promptTokens;
    private Integer completionTokens;
    private Integer latencyMs;
    private LocalDateTime createdAt;
    private LocalDateTime finishedAt;
}
