/*
 * 文件说明：内容治理服务：举报、违规、处罚、申诉、永久限制双人复核、处罚到期清理和岗位暂停/恢复。
 * 主要公开能力：listReports、reportDetail、resolveReport、secondReviewReport、listAppeals、createAppeal、resolveAppeal、listAppealsByCompany、listPenalties、expirePenalties。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.common.BizException;
import com.recruit.common.PageResp;
import com.recruit.domain.Appeal;
import com.recruit.domain.Company;
import com.recruit.domain.Job;
import com.recruit.domain.JobReport;
import com.recruit.domain.Penalty;
import com.recruit.domain.RecruiterProfile;
import com.recruit.domain.Violation;
import com.recruit.dto.Dtos;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.JobMapper;
import com.recruit.mapper.ModerationMapper;
import com.recruit.mapper.ReportMapper;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
public class ModerationService {

    private static final int[] RESTRICT_DAYS = {1, 3, 7, 15, 30};

    private final ReportMapper reportMapper;
    private final JobMapper jobMapper;
    private final CompanyMapper companyMapper;
    private final ModerationMapper moderationMapper;
    private final OutboxService outboxService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;
    private final UserMapper userMapper;

    public ModerationService(ReportMapper reportMapper, JobMapper jobMapper, CompanyMapper companyMapper,
                             ModerationMapper moderationMapper, OutboxService outboxService,
                             AuditService auditService, ObjectMapper objectMapper,
                             NotificationService notificationService, UserMapper userMapper) {
        this.reportMapper = reportMapper;
        this.jobMapper = jobMapper;
        this.companyMapper = companyMapper;
        this.moderationMapper = moderationMapper;
        this.outboxService = outboxService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.notificationService = notificationService;
        this.userMapper = userMapper;
    }

    // 方法说明：listReports：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public PageResp<Map<String, Object>> listReports(String status, String companyName, Long companyId,
                                                     String jobName, Long jobId, int page, int size) {
        int p = Math.max(1, Math.min(page, 1_000_000));
        int s = Math.min(Math.max(size, 1), 50);
        String safeStatus = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        String safeCompanyName = normalizeKeyword(companyName);
        String safeJobName = normalizeKeyword(jobName);
        long total = reportMapper.countReportsFiltered(safeStatus, safeCompanyName, companyId, safeJobName, jobId);
        List<Map<String, Object>> items = reportMapper.listReports(safeStatus, safeCompanyName, companyId,
                safeJobName, jobId, (p - 1) * s, s);
        return PageResp.of(items, p, s, total);
    }

    // 方法说明：reportDetail：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> reportDetail(Long id) {
        JobReport report = reportMapper.findById(id);
        if (report == null) {
            throw BizException.notFound("举报不存在");
        }
        Job job = report.getJobId() == null ? null : jobMapper.findJobById(report.getJobId());
        Company company = job == null ? null : companyMapper.findCompanyById(job.getCompanyId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("report", report);
        result.put("job", job);
        result.put("company", company);
        result.put("evidence", reportMapper.listEvidenceByReport(id));
        Object aiResult = null;
        if (report.getAiResult() != null && !report.getAiResult().isBlank()) {
            try {
                aiResult = objectMapper.readValue(report.getAiResult(), Object.class);
            } catch (Exception e) {
                aiResult = report.getAiResult();
            }
        }
        result.put("aiResult", aiResult);
        if (company != null) {
            result.put("activePenalties", moderationMapper.countActivePenaltyByCompany(company.getId(), LocalDateTime.now()));
        }
        return result;
    }

    // 方法说明：处理举报：由审核员提交结论并触发后续处罚/恢复。
    @Transactional
    public Map<String, Object> resolveReport(Long id, Dtos.ResolveRequest req, AuthUser admin) {
        JobReport report = reportMapper.findById(id);
        if (report == null) {
            throw BizException.notFound("举报不存在");
        }
        if ("CONFIRMED".equals(report.getStatus()) || "REJECTED".equals(report.getStatus())) {
            throw BizException.conflict("该举报已经处理过");
        }
        if ("AWAITING_SECOND_REVIEW".equals(report.getStatus())) {
            throw BizException.conflict("该举报正在等待另一名管理员复核永久处罚");
        }
        if (req == null || req.decision() == null) {
            throw BizException.badRequest("缺少处理决定");
        }
        String decision = req.decision().trim().toUpperCase();
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reportId", id);
        if ("CONFIRM".equals(decision)) {
            Job job = report.getJobId() == null ? null : jobMapper.findJobById(report.getJobId());
            if (job == null) {
                throw BizException.badRequest("举报关联的岗位不存在，无法确认处罚");
            }
            Long companyId = job.getCompanyId();
            Violation existingViolation = moderationMapper.findViolationByReportId(id);
            long confirmedCount = moderationMapper.countConfirmedViolationsSince(companyId, now.minusDays(90));
            long projectedCount = confirmedCount + (existingViolation == null ? 1 : 0);
            String proposedViolationType = req.violationType() == null || req.violationType().isBlank()
                    ? report.getReasonType() : req.violationType().trim().toUpperCase();
            if (projectedCount >= 6) {
                reportMapper.updatePendingSecondReview(id, req.note(), admin.userId(), now, proposedViolationType);
                auditService.log(admin.userId(), admin.role(), "REPORT_CONFIRM_PENDING_SECOND_REVIEW", "REPORT", id,
                        Map.of("companyId", companyId, "projectedViolationCount", projectedCount,
                                "pendingPenalty", "PERMANENT_RESTRICT"));
                List<Long> reviewers = userMapper.listAdminUserIds().stream()
                        .filter(userId -> !Objects.equals(userId, admin.userId())).toList();
                if (!reviewers.isEmpty()) {
                    notificationService.notifyAll(reviewers, "REPORT_REVIEW", "高风险处罚待复核",
                            "举报 #" + id + " 将触发永久限制，需要另一名管理员复核", "/admin");
                }
                result.put("status", "AWAITING_SECOND_REVIEW");
                result.put("message", "永久限制属于高风险处罚，已提交另一名管理员复核");
                return result;
            }
            Violation violation = existingViolation;
            if (violation == null) {
                violation = new Violation();
                violation.setCompanyId(companyId);
                violation.setJobId(job.getId());
                violation.setReportId(id);
                violation.setViolationType(proposedViolationType);
                violation.setDescription(req.note() == null ? report.getDescription() : req.note());
                violation.setStatus("CONFIRMED");
                violation.setConfirmedBy(admin.userId());
                violation.setConfirmedAt(now);
                moderationMapper.insertViolation(violation);
            }
            long count = moderationMapper.countConfirmedViolationsSince(companyId, now.minusDays(90));
            Penalty penalty = new Penalty();
            penalty.setSubjectType("COMPANY");
            penalty.setSubjectId(companyId);
            penalty.setCompanyId(companyId);
            penalty.setViolationId(violation.getId());
            penalty.setStartAt(now);
            penalty.setStatus("ACTIVE");
            penalty.setReason(req.note());
            penalty.setCreatedBy(admin.userId());
            if (count >= 6) {
                penalty.setPenaltyType("PERMANENT_RESTRICT");
                penalty.setDurationDays(0);
                penalty.setEndAt(null);
            } else {
                int duration = RESTRICT_DAYS[(int) Math.max(0, count - 1)];
                penalty.setPenaltyType("RESTRICT_RECRUITING");
                penalty.setDurationDays(duration);
                penalty.setEndAt(now.plusDays(duration));
            }
            moderationMapper.insertPenalty(penalty);
            jobMapper.updateModeration(job.getId(), "REMOVED");
            outboxService.jobSync(job.getId());
            reportMapper.updateResolve(id, "CONFIRMED", "VIOLATION_CONFIRMED",
                    req.note(), admin.userId(), now);
            auditService.log(admin.userId(), admin.role(), "REPORT_CONFIRM", "REPORT", id,
                    Map.of("companyId", companyId, "violationId", violation.getId(),
                            "penaltyId", penalty.getId(), "penaltyType", penalty.getPenaltyType()));
            result.put("status", "CONFIRMED");
            result.put("violationId", violation.getId());
            result.put("penaltyId", penalty.getId());
            result.put("penaltyType", penalty.getPenaltyType());
            result.put("durationDays", penalty.getDurationDays());
            result.put("endAt", penalty.getEndAt());
            notificationService.notify(report.getReporterUserId(), "REPORT", "举报处理结果",
                    "你提交的举报已确认违规，平台已处理", "/jobs/" + job.getId());
            notificationService.notifyAll(companyMapper.listRecruiterUserIdsByCompany(companyId), "MODERATION",
                    "企业处罚通知", "企业被确认违规，招聘功能受到限制，请在处罚页查看并申诉", "/recruiter");
            return result;
        }
        if ("REJECT".equals(decision)) {
            reportMapper.updateResolve(id, "REJECTED", "REJECTED", req.note(), admin.userId(), now);
            if (Boolean.TRUE.equals(report.getAutoActioned()) && report.getJobId() != null) {
                Job job = jobMapper.findJobById(report.getJobId());
                if (job != null && ("SUSPENDED".equals(job.getModerationStatus())
                        || "REMOVED".equals(job.getModerationStatus()))) {
                    jobMapper.updateModeration(job.getId(), "NORMAL");
                    outboxService.jobSync(job.getId());
                }
            }
            auditService.log(admin.userId(), admin.role(), "REPORT_REJECT", "REPORT", id,
                    Map.of("note", req.note() == null ? "" : req.note()));
            result.put("status", "REJECTED");
            notificationService.notify(report.getReporterUserId(), "REPORT", "举报处理结果",
                    "你提交的举报已被驳回，感谢你的监督", report.getJobId() == null ? "/jobs" : "/jobs/" + report.getJobId());
            if (Boolean.TRUE.equals(report.getAutoActioned()) && report.getJobId() != null) {
                Job job = jobMapper.findJobById(report.getJobId());
                if (job != null) {
                    notificationService.notifyAll(companyMapper.listRecruiterUserIdsByCompany(job.getCompanyId()),
                            "MODERATION", "岗位已恢复", "岗位「" + job.getTitle() + "」的自动暂停已解除",
                            "/recruiter");
                }
            }
            return result;
        }
        throw BizException.badRequest("仅支持 CONFIRM 或 REJECT");
    }

    // 方法说明：secondReviewReport：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> secondReviewReport(Long id, Dtos.SecondReviewRequest req, AuthUser reviewer) {
        JobReport report = reportMapper.findById(id);
        if (report == null) {
            throw BizException.notFound("举报不存在");
        }
        if (!"AWAITING_SECOND_REVIEW".equals(report.getStatus())) {
            throw BizException.conflict("该举报当前不在待复核状态");
        }
        if (req == null || req.decision() == null) {
            throw BizException.badRequest("缺少复核决定");
        }
        if (Objects.equals(report.getResolvedBy(), reviewer.userId())) {
            throw BizException.forbidden("不能复核自己提交的永久处罚");
        }
        String decision = req.decision().trim().toUpperCase();
        LocalDateTime now = LocalDateTime.now();
        Job job = report.getJobId() == null ? null : jobMapper.findJobById(report.getJobId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reportId", id);
        if ("APPROVE".equals(decision) || "CONFIRM".equals(decision)) {
            if (job == null) {
                throw BizException.badRequest("举报关联岗位不存在，无法确认处罚");
            }
            Long companyId = job.getCompanyId();
            Violation violation = moderationMapper.findViolationByReportId(id);
            if (violation == null) {
                violation = new Violation();
                violation.setCompanyId(companyId);
                violation.setJobId(job.getId());
                violation.setReportId(id);
                violation.setViolationType(report.getPendingViolationType() == null
                        ? report.getReasonType() : report.getPendingViolationType());
                violation.setDescription(report.getResolutionNote() == null
                        ? report.getDescription() : report.getResolutionNote());
                violation.setStatus("CONFIRMED");
                violation.setConfirmedBy(reviewer.userId());
                violation.setConfirmedAt(now);
                moderationMapper.insertViolation(violation);
            }
            Penalty penalty = new Penalty();
            penalty.setSubjectType("COMPANY");
            penalty.setSubjectId(companyId);
            penalty.setCompanyId(companyId);
            penalty.setViolationId(violation.getId());
            penalty.setPenaltyType("PERMANENT_RESTRICT");
            penalty.setDurationDays(0);
            penalty.setStartAt(now);
            penalty.setEndAt(null);
            penalty.setStatus("ACTIVE");
            penalty.setReason(report.getResolutionNote());
            penalty.setCreatedBy(reviewer.userId());
            moderationMapper.insertPenalty(penalty);
            jobMapper.updateModeration(job.getId(), "REMOVED");
            outboxService.jobSync(job.getId());
            reportMapper.updateResolve(id, "CONFIRMED", "VIOLATION_CONFIRMED",
                    report.getResolutionNote(), report.getResolvedBy(), report.getResolvedAt());
            reportMapper.updateSecondReview(id, reviewer.userId(), now, req.note());
            auditService.log(reviewer.userId(), reviewer.role(), "REPORT_SECOND_REVIEW_APPROVE", "REPORT", id,
                    Map.of("companyId", companyId, "violationId", violation.getId(),
                            "penaltyId", penalty.getId(), "penaltyType", "PERMANENT_RESTRICT"));
            result.put("status", "CONFIRMED");
            result.put("violationId", violation.getId());
            result.put("penaltyId", penalty.getId());
            result.put("penaltyType", penalty.getPenaltyType());
            notificationService.notify(report.getReporterUserId(), "REPORT", "举报处理结果",
                    "你提交的举报经复核确认违规，平台已处理", "/jobs/" + job.getId());
            notificationService.notifyAll(companyMapper.listRecruiterUserIdsByCompany(companyId), "MODERATION",
                    "企业处罚通知", "企业被确认违规，招聘功能受到永久限制，请在处罚页查看并申诉", "/recruiter");
            return result;
        }
        if ("REJECT".equals(decision) || "REJECTED".equals(decision)) {
            reportMapper.updateResolve(id, "REJECTED", "SECOND_REVIEW_REJECTED",
                    req.note() == null ? report.getResolutionNote() : req.note(),
                    report.getResolvedBy(), report.getResolvedAt());
            reportMapper.updateSecondReview(id, reviewer.userId(), now, req.note());
            if (Boolean.TRUE.equals(report.getAutoActioned()) && job != null) {
                if ("SUSPENDED".equals(job.getModerationStatus()) || "REMOVED".equals(job.getModerationStatus())) {
                    jobMapper.updateModeration(job.getId(), "NORMAL");
                    outboxService.jobSync(job.getId());
                }
            }
            auditService.log(reviewer.userId(), reviewer.role(), "REPORT_SECOND_REVIEW_REJECT", "REPORT", id,
                    Map.of("note", req.note() == null ? "" : req.note()));
            result.put("status", "REJECTED");
            notificationService.notify(report.getReporterUserId(), "REPORT", "举报处理结果",
                    "你提交的举报经复核后未通过，感谢你的监督",
                    report.getJobId() == null ? "/jobs" : "/jobs/" + report.getJobId());
            return result;
        }
        throw BizException.badRequest("复核仅支持 APPROVE 或 REJECT");
    }

    // 方法说明：listAppeals：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public PageResp<Map<String, Object>> listAppeals(String status, String companyName, Long companyId,
                                                     int page, int size) {
        int p = Math.max(1, Math.min(page, 1_000_000));
        int s = Math.min(Math.max(size, 1), 100);
        String safeStatus = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        String safeCompanyName = normalizeKeyword(companyName);
        long total = moderationMapper.countAppeals(safeStatus, safeCompanyName, companyId);
        List<Map<String, Object>> items = moderationMapper.listAppealsPaged(safeStatus, safeCompanyName,
                companyId, (p - 1) * s, s);
        return PageResp.of(items, p, s, total);
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String value = keyword.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > 100) {
            throw BizException.badRequest("搜索关键词不能超过 100 个字符");
        }
        return value;
    }

    // 方法说明：提交申诉：针对处罚记录创建申诉流程。
    @Transactional
    public Map<String, Object> createAppeal(Dtos.AppealRequest req, AuthUser user) {
        if (req == null || req.penaltyId() == null) {
            throw BizException.badRequest("缺少处罚编号");
        }
        RecruiterProfile recruiter = companyMapper.findRecruiterByUserId(user.userId());
        if (recruiter == null) {
            throw BizException.forbidden("仅企业招聘者可申诉");
        }
        if (!Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())) {
            throw BizException.forbidden("仅企业管理员可发起申诉");
        }
        Penalty penalty = moderationMapper.findPenaltyById(req.penaltyId());
        if (penalty == null) {
            throw BizException.notFound("处罚记录不存在");
        }
        if (!Objects.equals(penalty.getCompanyId(), recruiter.getCompanyId())) {
            throw BizException.forbidden("无权申诉该处罚");
        }
        Appeal appeal = new Appeal();
        appeal.setPenaltyId(penalty.getId());
        appeal.setViolationId(penalty.getViolationId());
        appeal.setCompanyId(penalty.getCompanyId());
        appeal.setAppellantUserId(user.userId());
        appeal.setReason(req.reason());
        appeal.setStatus("PENDING");
        moderationMapper.insertAppeal(appeal);
        auditService.log(user.userId(), user.role(), "APPEAL_CREATE", "PENALTY", penalty.getId(),
                Map.of("appealId", appeal.getId()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("appealId", appeal.getId());
        result.put("status", appeal.getStatus());
        return result;
    }

    // 方法说明：处理申诉：撤销处罚并恢复相关岗位或功能。
    @Transactional
    public Map<String, Object> resolveAppeal(Long id, Dtos.AppealResolveRequest req, AuthUser admin) {
        Appeal appeal = moderationMapper.findAppealById(id);
        if (appeal == null) {
            throw BizException.notFound("申诉不存在");
        }
        if (!"PENDING".equals(appeal.getStatus())) {
            throw BizException.conflict("申诉已处理");
        }
        if (req == null || req.decision() == null) {
            throw BizException.badRequest("缺少处理决定");
        }
        String decision = req.decision().trim().toUpperCase();
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("appealId", id);
        if ("APPROVE".equals(decision)) {
            Penalty penalty = moderationMapper.findPenaltyById(appeal.getPenaltyId());
            if (penalty != null) {
                moderationMapper.updatePenaltyStatus(penalty.getId(), "REVOKED", admin.userId(), now);
            }
            Violation violation = appeal.getViolationId() == null ? null
                    : moderationMapper.findViolationById(appeal.getViolationId());
            if (violation != null) {
                moderationMapper.revokeViolation(violation.getId(), admin.userId(), now);
                if (violation.getJobId() != null) {
                    Job job = jobMapper.findJobById(violation.getJobId());
                    if (job != null && ("REMOVED".equals(job.getModerationStatus())
                            || "SUSPENDED".equals(job.getModerationStatus()))) {
                        jobMapper.updateModeration(job.getId(), "NORMAL");
                        outboxService.jobSync(job.getId());
                    }
                }
            }
            moderationMapper.resolveAppeal(id, "APPROVED", admin.userId(), req.note(), now);
            auditService.log(admin.userId(), admin.role(), "APPEAL_APPROVE", "APPEAL", id,
                    Map.of("penaltyId", appeal.getPenaltyId()));
            result.put("status", "APPROVED");
            notificationService.notify(appeal.getAppellantUserId(), "APPEAL", "申诉已通过",
                    "你的申诉已通过，相关处罚和岗位限制已撤销", "/recruiter");
            return result;
        }
        if ("REJECT".equals(decision)) {
            moderationMapper.resolveAppeal(id, "REJECTED", admin.userId(), req.note(), now);
            auditService.log(admin.userId(), admin.role(), "APPEAL_REJECT", "APPEAL", id,
                    Map.of("note", req.note() == null ? "" : req.note()));
            result.put("status", "REJECTED");
            notificationService.notify(appeal.getAppellantUserId(), "APPEAL", "申诉被驳回",
                    "你的申诉未通过，处罚仍生效", "/recruiter");
            return result;
        }
        throw BizException.badRequest("仅支持 APPROVE 或 REJECT");
    }

    // 方法说明：listAppealsByCompany：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public List<Map<String, Object>> listAppealsByCompany(AuthUser user) {
        RecruiterProfile recruiter = companyMapper.findRecruiterByUserId(user.userId());
        if (recruiter == null) {
            throw BizException.forbidden("仅企业招聘者可查看");
        }
        return moderationMapper.listAppealsByCompany(recruiter.getCompanyId());
    }

    // 方法说明：listPenalties：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public PageResp<Map<String, Object>> listPenalties(String companyName, Long companyId, int page, int size) {
        int p = Math.max(1, Math.min(page, 1_000_000));
        int s = Math.min(Math.max(size, 1), 100);
        String safeCompanyName = normalizeKeyword(companyName);
        long total = moderationMapper.countPenalties(safeCompanyName, companyId);
        List<Map<String, Object>> items = moderationMapper.listPenaltiesPaged(safeCompanyName, companyId,
                (p - 1) * s, s);
        return PageResp.of(items, p, s, total);
    }

    // 方法说明：expirePenalties：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @Scheduled(initialDelay = 45000, fixedDelay = 60000)
    public void expirePenalties() {
        try {
            moderationMapper.expirePenalties(LocalDateTime.now());
        } catch (Exception e) {
            log.warn("Expire penalties failed: {}", e.getMessage());
        }
    }
}
