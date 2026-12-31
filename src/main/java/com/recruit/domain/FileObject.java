/*
 * 文件说明：数据库实体：FileObject。字段与业务表/查询结果映射，主要用于承载数据；业务规则由 Service 处理。主要字段：id、ownerUserId、purpose、originalName、storagePath、fileType、mimeType、sizeBytes、sha256、accessLevel、status、retentionUntil、createdAt、deletedAt。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.domain;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class FileObject {
    private Long id;
    private Long ownerUserId;
    private String purpose;
    private String originalName;
    private String storagePath;
    private String fileType;
    private String mimeType;
    private Long sizeBytes;
    private String sha256;
    private String accessLevel;
    private String status;
    private LocalDate retentionUntil;
    private LocalDateTime createdAt;
    private LocalDateTime deletedAt;
}
