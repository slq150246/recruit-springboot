/*
 * 文件说明：举报业务：提交举报、我的举报、证据保存、状态流转和 AI 初审任务投递。
 * 主要公开能力：create、listMine。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.common.BizException;
import com.recruit.domain.FileObject;
import com.recruit.domain.Job;
import com.recruit.domain.JobReport;
import com.recruit.domain.ReportEvidence;
import com.recruit.dto.Dtos;
import com.recruit.mapper.JobMapper;
import com.recruit.mapper.ReportMapper;
import com.recruit.security.AuthUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
public class ReportService {

    private static final Set<String> REASONS = Set.of("OUTSOURCING_MISLABEL", "DORMANT_JOB",
            "FAKE_SALARY", "FAKE_JOB", "DUPLICATE", "HARASSMENT", "OTHER");

    private final ReportMapper reportMapper;
    private final JobMapper jobMapper;
    private final FileStorageService fileStorageService;
    private final OutboxService outboxService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public ReportService(ReportMapper reportMapper, JobMapper jobMapper, FileStorageService fileStorageService,
                         OutboxService outboxService, AuditService auditService, ObjectMapper objectMapper) {
        this.reportMapper = reportMapper;
        this.jobMapper = jobMapper;
        this.fileStorageService = fileStorageService;
        this.outboxService = outboxService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    // 方法说明：create：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> create(Dtos.ReportRequest req, AuthUser user) {
        if (req == null || req.targetId() == null) {
            throw BizException.badRequest("缺少举报对象");
        }
        String targetType = req.targetType() == null || req.targetType().isBlank()
                ? "JOB" : req.targetType().trim().toUpperCase();
        if (!"JOB".equals(targetType)) {
            throw BizException.badRequest("目前仅支持举报岗位");
        }
        if (req.reasonType() == null) {
            throw BizException.badRequest("请选择举报原因");
        }
        String reasonType = req.reasonType().trim().toUpperCase();
        if (!REASONS.contains(reasonType)) {
            throw BizException.badRequest("不支持的举报原因");
        }
        Job job = jobMapper.findJobById(req.targetId());
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        List<Long> evidenceIds = req.evidenceFileIds() == null ? List.of() : new ArrayList<>(
                new LinkedHashSet<>(req.evidenceFileIds().stream().filter(java.util.Objects::nonNull).toList()));
        if ((req.description() == null || req.description().isBlank()) && evidenceIds.isEmpty()) {
            throw BizException.badRequest("请填写举报说明或上传证据");
        }
        if (req.description() != null && req.description().length() > 2000) {
            throw BizException.badRequest("举报说明最多 2000 个字符");
        }
        if (req.description() != null && req.description().chars().anyMatch(ch -> ch == 0)) {
            throw BizException.badRequest("举报说明包含非法字符");
        }
        List<FileObject> files = new ArrayList<>();
        for (Long fileId : evidenceIds) {
            files.add(fileStorageService.findOwnedOrThrow(fileId, user));
        }

        JobReport report = new JobReport();
        report.setReporterUserId(user.userId());
        report.setTargetType(targetType);
        report.setTargetId(job.getId());
        report.setJobId(job.getId());
        report.setReasonType(reasonType);
        report.setDescription(req.description());
        report.setJobSnapshot(snapshot(job));
        report.setStatus("SUBMITTED");
        report.setAutoActioned(false);
        report.setHumanReviewRequired(true);
        reportMapper.insertReport(report);

        for (FileObject file : files) {
            ReportEvidence evidence = new ReportEvidence();
            evidence.setReportId(report.getId());
            evidence.setFileObjectId(file.getId());
            evidence.setUploaderUserId(user.userId());
            reportMapper.insertEvidence(evidence);
        }
        outboxService.reportTriage(report.getId());
        auditService.log(user.userId(), user.role(), "REPORT_CREATE", "REPORT", report.getId(),
                Map.of("jobId", job.getId(), "reasonType", reasonType));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reportId", report.getId());
        result.put("status", report.getStatus());
        result.put("message", "已提交，AI 初审中");
        return result;
    }

    // 方法说明：listMine：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public List<Map<String, Object>> listMine(AuthUser user) {
        return reportMapper.listMyReports(user.userId());
    }

    private String snapshot(Job job) {
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("id", job.getId());
            data.put("companyId", job.getCompanyId());
            data.put("title", job.getTitle());
            data.put("city", job.getCity());
            data.put("employmentType", job.getEmploymentType());
            data.put("declarationStatus", job.getDeclarationStatus());
            data.put("contractSigner", job.getContractSigner());
            data.put("workSiteType", job.getWorkSiteType());
            data.put("clientName", job.getClientName());
            data.put("description", job.getDescription());
            data.put("lifecycleStatus", job.getLifecycleStatus());
            data.put("moderationStatus", job.getModerationStatus());
            data.put("activityLevel", job.getActivityLevel());
            return objectMapper.writeValueAsString(data);
        } catch (Exception e) {
            return "{}";
        }
    }
}
