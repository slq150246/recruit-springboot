/*
 * 文件说明：举报证据保留期清理：删除超过配置天数的证据文件和记录。
 * 主要公开能力：scheduledCleanup、cleanup。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.mapper.ReportMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class EvidenceRetentionService {

    private final ReportMapper reportMapper;
    private final FileStorageService fileStorageService;
    private final AuditService auditService;
    private final int retentionDays;

    public EvidenceRetentionService(ReportMapper reportMapper, FileStorageService fileStorageService,
                                    AuditService auditService,
                                    @Value("${app.evidence.retention-days:180}") int retentionDays) {
        this.reportMapper = reportMapper;
        this.fileStorageService = fileStorageService;
        this.auditService = auditService;
        this.retentionDays = retentionDays;
    }

    // 方法说明：scheduledCleanup：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Scheduled(initialDelay = 60000, fixedDelay = 21600000)
    public void scheduledCleanup() {
        try {
            cleanup();
        } catch (Exception e) {
            log.warn("Evidence retention cleanup failed: {}", e.getMessage());
        }
    }

    // 方法说明：cleanup：删除、撤销或清理对应数据；注意关联数据和权限约束。
    public Map<String, Object> cleanup() {
        Map<String, Object> result = new LinkedHashMap<>();
        if (retentionDays <= 0) {
            result.put("enabled", false);
            result.put("reports", 0);
            result.put("files", 0);
            return result;
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retentionDays);
        List<Long> reportIds = reportMapper.listResolvedReportIdsBefore(cutoff);
        int reportCount = 0;
        int fileCount = 0;
        for (Long reportId : reportIds) {
            List<Map<String, Object>> evidence = reportMapper.listEvidenceByReport(reportId);
            for (Map<String, Object> item : evidence) {
                Object fileIdValue = item.get("fileId");
                if (fileIdValue instanceof Number number) {
                    fileStorageService.deleteFile(number.longValue());
                    fileCount++;
                }
            }
            reportMapper.deleteEvidenceByReport(reportId);
            reportCount++;
            auditService.log(null, "SYSTEM", "EVIDENCE_RETENTION_CLEANUP", "REPORT", reportId,
                    Map.of("retentionDays", retentionDays, "fileCount", evidence.size()));
        }
        result.put("enabled", true);
        result.put("retentionDays", retentionDays);
        result.put("reports", reportCount);
        result.put("files", fileCount);
        result.put("cutoff", cutoff);
        return result;
    }
}
