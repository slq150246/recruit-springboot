/*
 * 文件说明：岗位 JD 审核服务：规则与 AI 检查、人工复核申请、检查结果落库和发布阻断。
 * 主要公开能力：gate、enqueueManual、latest、afterCommit、process、recoverPendingChecks、view、adminList、requestManualReview、autoPassed、isAdminApproved、review、confirmCount、isConfirmed、confirm、contentHash。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.common.PageResp;
import com.recruit.domain.Company;
import com.recruit.domain.Job;
import com.recruit.domain.JobJdCheck;
import com.recruit.domain.JobJdCheckAdminReview;
import com.recruit.domain.JobJdCheckManualRequest;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.JobJdCheckAdminReviewMapper;
import com.recruit.mapper.JobJdCheckManualRequestMapper;
import com.recruit.mapper.JobJdCheckConfirmationMapper;
import com.recruit.mapper.JobJdCheckMapper;
import com.recruit.mapper.JobMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class JobJdCheckService {

    private final JobJdCheckMapper checkMapper;
    private final JobJdCheckConfirmationMapper confirmationMapper;
    private final JobJdCheckAdminReviewMapper adminReviewMapper;
    private final JobJdCheckManualRequestMapper manualRequestMapper;
    private final JobMapper jobMapper;
    private final CompanyMapper companyMapper;
    private final JobAiService jobAiService;
    private final OutboxService outboxService;
    private final NotificationService notificationService;
    private final SearchIndexService searchIndexService;
    private final Executor jdCheckExecutor;
    private final ObjectMapper objectMapper;

    public JobJdCheckService(JobJdCheckMapper checkMapper, JobJdCheckConfirmationMapper confirmationMapper,
                             JobJdCheckAdminReviewMapper adminReviewMapper,
                             JobJdCheckManualRequestMapper manualRequestMapper,
                             JobMapper jobMapper, CompanyMapper companyMapper,
                             JobAiService jobAiService, OutboxService outboxService,
                             NotificationService notificationService, SearchIndexService searchIndexService,
                             @Qualifier("jdCheckExecutor") Executor jdCheckExecutor,
                             ObjectMapper objectMapper) {
        this.checkMapper = checkMapper;
        this.confirmationMapper = confirmationMapper;
        this.adminReviewMapper = adminReviewMapper;
        this.manualRequestMapper = manualRequestMapper;
        this.jobMapper = jobMapper;
        this.companyMapper = companyMapper;
        this.jobAiService = jobAiService;
        this.outboxService = outboxService;
        this.notificationService = notificationService;
        this.searchIndexService = searchIndexService;
        this.jdCheckExecutor = jdCheckExecutor;
        this.objectMapper = objectMapper;
    }

    /**
     * Returns the current check for the job content. If none exists, enqueue one.
     * A completed check is returned even when it is blocking; the caller decides whether to publish.
     */
    public JobJdCheck gate(Job job, Company company, Long requestedByUserId) {
        String hash = contentHash(job, company);
        JobJdCheck latest = checkMapper.findLatestByJobAndHash(job.getId(), hash);
        if (latest != null) {
            boolean completedAndPassed = "COMPLETED".equals(latest.getStatus())
                    && (autoPassed(latest) || isAdminApproved(latest.getId()));
            boolean inProgress = "PENDING".equals(latest.getStatus()) || "RUNNING".equals(latest.getStatus());
            // A failed or rejected check is never reused: publishing again always creates a fresh check.
            if (completedAndPassed || inProgress) {
                return latest;
            }
        }
        return enqueue(job, company, requestedByUserId, hash);
    }

    // 方法说明：enqueueManual：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public JobJdCheck enqueueManual(Job job, Company company, Long requestedByUserId) {
        return enqueue(job, company, requestedByUserId, contentHash(job, company));
    }

    // 方法说明：latest：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public JobJdCheck latest(Job job, Company company) {
        return checkMapper.findLatestByJobAndHash(job.getId(), contentHash(job, company));
    }

    private JobJdCheck enqueue(Job job, Company company, Long requestedByUserId, String hash) {
        JobJdCheck check = new JobJdCheck();
        check.setJobId(job.getId());
        check.setContentHash(hash);
        check.setStatus("PENDING");
        check.setDeclaredConflict(false);
        check.setBlockingCount(0);
        check.setRequestedByUserId(requestedByUserId);
        checkMapper.insertCheck(check);
        outboxService.jdCheck(check.getId(), job.getId());
        submitLocalCheckAfterCommit(check.getId());
        return check;
    }

    private void submitLocalCheckAfterCommit(Long checkId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                // 方法说明：afterCommit：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
                @Override
                public void afterCommit() {
                    submitLocalCheck(checkId);
                }
            });
        } else {
            submitLocalCheck(checkId);
        }
    }

    private void submitLocalCheck(Long checkId) {
        try {
            CompletableFuture.runAsync(() -> process(checkId), jdCheckExecutor)
                    .exceptionally(e -> {
                        log.warn("Local JD check worker failed for {}: {}", checkId, e.getMessage());
                        return null;
                    });
        } catch (Exception e) {
            log.warn("Unable to submit local JD check {}: {}", checkId, e.getMessage());
        }
    }

    // 方法说明：process：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public void process(Long checkId) {
        JobJdCheck check = checkMapper.findById(checkId);
        if (check == null || "COMPLETED".equals(check.getStatus()) || "FAILED".equals(check.getStatus())) {
            return;
        }
        LocalDateTime startedAt = LocalDateTime.now();
        if (checkMapper.markRunning(checkId, startedAt) == 0) {
            return;
        }
        try {
            Job job = jobMapper.findJobById(check.getJobId());
            if (job == null) {
                throw new IllegalStateException("岗位不存在");
            }
            Company company = companyMapper.findCompanyById(job.getCompanyId());
            if (company == null) {
                throw new IllegalStateException("企业不存在");
            }
            Map<String, Object> result = jobAiService.checkForJob(job, company);
            String json = objectMapper.writeValueAsString(result);
            boolean conflict = Boolean.TRUE.equals(result.get("declaredConflict"));
            int blocking = countBlocking(result.get("complianceIssues"));
            checkMapper.markCompleted(checkId, String.valueOf(result.get("source")), json, conflict, blocking,
                    LocalDateTime.now());
            applyAsyncOutcome(check, job, company, result);
        } catch (Exception e) {
            log.warn("JD check failed for check {}: {}", checkId, e.getMessage());
            checkMapper.markFailed(checkId, truncate(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), 500),
                    LocalDateTime.now());
            applyFailedOutcome(check);
        }
    }

    private void applyFailedOutcome(JobJdCheck check) {
        try {
            Job job = jobMapper.findJobById(check.getJobId());
            Company company = job == null ? null : companyMapper.findCompanyById(job.getCompanyId());
            if (job == null || company == null
                    || (!"REVIEWING".equals(job.getLifecycleStatus()) && !"PUBLISHED".equals(job.getLifecycleStatus()))
                    || !contentHash(job, company).equals(check.getContentHash())) {
                return;
            }
            jobMapper.updateLifecycle(job.getId(), "DRAFT", null);
            jobMapper.updateModeration(job.getId(), "REJECTED");
            outboxService.jobSync(job.getId());
            safeDeleteIndex(job.getId());
            notificationService.notifyAll(companyMapper.listRecruiterUserIdsByCompany(company.getId()),
                    "AI_CHECK", "岗位未通过",
                    "《" + job.getTitle() + "》AI JD 校验执行失败，岗位未通过，请稍后重新发布。",
                    "/recruiter");
        } catch (Exception e) {
            log.warn("Unable to reset job {} after JD check failure: {}", check.getJobId(), e.getMessage());
        }
    }

    /**
     * Publishing is immediate. The background check enforces the compliance gate:
     * if the current published content fails, the job is taken offline automatically.
     */
    private void applyAsyncOutcome(JobJdCheck check, Job job, Company company, Map<String, Object> result) {
        String lifecycle = job.getLifecycleStatus();
        if (!"REVIEWING".equals(lifecycle) && !"PUBLISHED".equals(lifecycle)) {
            return;
        }
        if (!contentHash(job, company).equals(check.getContentHash())) {
            return;
        }
        boolean passed = Boolean.TRUE.equals(result.get("autoPassed"));
        if ("REVIEWING".equals(lifecycle)) {
            if (passed) {
                LocalDateTime now = LocalDateTime.now();
                jobMapper.publishJob(job.getId(), now, now.plusDays(45));
                outboxService.jobSync(job.getId());
                safeIndex(job.getId());
                notificationService.notifyAll(companyMapper.listRecruiterUserIdsByCompany(company.getId()),
                        "AI_CHECK", "岗位审核通过，已上线",
                        "《" + job.getTitle() + "》已通过规则和 AI JD 校验，现已在招。",
                        "/recruiter");
            } else {
                jobMapper.updateLifecycle(job.getId(), "DRAFT", null);
                jobMapper.updateModeration(job.getId(), "REJECTED");
                outboxService.jobSync(job.getId());
                safeDeleteIndex(job.getId());
                notificationService.notifyAll(companyMapper.listRecruiterUserIdsByCompany(company.getId()),
                        "AI_CHECK", "岗位未通过",
                        "《" + job.getTitle() + "》未通过规则和 AI JD 校验。请根据审核结果修改后重新发布。",
                        "/recruiter");
            }
            return;
        }
        // Backward-compatible safety path: an already-published job whose current content fails.
        if (passed) {
            return;
        }
        jobMapper.updateLifecycle(job.getId(), "DRAFT", null);
        jobMapper.updateModeration(job.getId(), "REJECTED");
        outboxService.jobSync(job.getId());
        safeDeleteIndex(job.getId());
        notificationService.notifyAll(companyMapper.listRecruiterUserIdsByCompany(company.getId()),
                "AI_CHECK", "岗位未通过，已自动下架",
                "《" + job.getTitle() + "》未通过 AI JD 校验，已自动下架。请根据检查结果修改后重新发布。",
                "/recruiter");
    }

    private void safeIndex(Long jobId) {
        try {
            searchIndexService.indexJob(jobId);
        } catch (Exception e) {
            log.warn("Direct search index update failed for job {} (Kafka retry may follow): {}", jobId, e.getMessage());
        }
    }

    private void safeDeleteIndex(Long jobId) {
        try {
            searchIndexService.deleteJob(jobId);
        } catch (Exception e) {
            log.warn("Direct search index delete failed for job {} (Kafka retry may follow): {}", jobId, e.getMessage());
        }
    }

    /**
     * Kafka may be temporarily unavailable (or a pod may have restarted mid-check).
     * Recover pending checks over time and repair jobs that were published while
     * their check was still pending.
     */
    @Scheduled(initialDelay = 6000, fixedDelay = 8000)
    public void recoverPendingChecks() {
        List<JobJdCheck> pending;
        try {
            checkMapper.resetStaleRunning(LocalDateTime.now().minusMinutes(10));
            pending = checkMapper.listPending(20);
            log.info("JD pending recovery: {} checks", pending.size());
        } catch (Exception e) {
            log.warn("Unable to load pending JD checks: {}", e.getMessage());
            return;
        }
        for (JobJdCheck check : pending) {
            try {
                Job job = jobMapper.findJobById(check.getJobId());
                Company company = job == null ? null : companyMapper.findCompanyById(job.getCompanyId());
                if (job != null && company != null && "PUBLISHED".equals(job.getLifecycleStatus())
                        && contentHash(job, company).equals(check.getContentHash())) {
                    jobMapper.updateModeration(job.getId(), "NORMAL");
                    jobMapper.updateLifecycle(job.getId(), "REVIEWING", null);
                    outboxService.jobSync(job.getId());
                    safeDeleteIndex(job.getId());
                }
                submitLocalCheck(check.getId());
            } catch (Exception e) {
                log.warn("Recover JD check {} failed: {}", check.getId(), e.getMessage());
            }
        }
    }

    // 方法说明：view：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> view(JobJdCheck check) {
        Map<String, Object> view = new LinkedHashMap<>();
        if (check == null) {
            view.put("status", "NONE");
            view.put("checkId", null);
            view.put("result", null);
            return view;
        }
        view.put("checkId", check.getId());
        view.put("status", check.getStatus());
        view.put("source", check.getSource());
        view.put("declaredConflict", Boolean.TRUE.equals(check.getDeclaredConflict()));
        view.put("blockingCount", check.getBlockingCount() == null ? 0 : check.getBlockingCount());
        view.put("confirmCount", confirmCount(check));
        view.put("confirmed", isConfirmed(check.getId()));
        JobJdCheckAdminReview adminReview = adminReviewMapper.findByCheckId(check.getId());
        boolean adminApproved = adminReview != null && "APPROVED".equals(adminReview.getDecision());
        boolean autoPassed = "COMPLETED".equals(check.getStatus()) && autoPassed(check);
        view.put("adminReview", adminReview);
        view.put("adminApproved", adminApproved);
        view.put("autoPassed", autoPassed);
        view.put("manualReviewRequest", manualRequestMapper.findByCheckId(check.getId()));
        view.put("passed", autoPassed || adminApproved);
        view.put("errorMessage", check.getErrorMessage());
        view.put("createdAt", check.getCreatedAt());
        view.put("startedAt", check.getStartedAt());
        view.put("finishedAt", check.getFinishedAt());
        view.put("result", parseResult(check.getResult()));
        return view;
    }

    // 方法说明：adminList：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public PageResp<Map<String, Object>> adminList(String status, String reviewState,
                                                   String companyName, Long companyId,
                                                   String jobName, Long jobId,
                                                   int page, int size) {
        int p = Math.max(1, Math.min(page, 1_000_000));
        int s = Math.min(Math.max(size, 1), 100);
        String safeStatus = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        String safeReview = reviewState == null || reviewState.isBlank() ? null : reviewState.trim().toUpperCase();
        String safeCompanyName = normalizeKeyword(companyName);
        String safeJobName = normalizeKeyword(jobName);
        long total = checkMapper.countRecentChecks(safeStatus, safeReview, safeCompanyName, companyId,
                safeJobName, jobId);
        List<Map<String, Object>> rows = checkMapper.listRecentChecks(safeStatus, safeReview, safeCompanyName,
                companyId, safeJobName, jobId, (p - 1) * s, s);
        for (Map<String, Object> row : rows) {
            Object raw = row.get("result");
            Map<String, Object> result = parseResult(raw == null ? null : String.valueOf(raw));
            row.put("result", result);
            row.put("confirmCount", result == null ? 0 : countLevel(result.get("complianceIssues"), "CONFIRM"));
            Object id = row.get("checkId");
            row.put("confirmed", id instanceof Number n && isConfirmed(n.longValue()));
            Long checkId = id instanceof Number n ? n.longValue() : null;
            JobJdCheckAdminReview review = checkId == null ? null : adminReviewMapper.findByCheckId(checkId);
            row.put("adminReview", review);
            row.put("adminApproved", review != null && "APPROVED".equals(review.getDecision()));
            row.put("manualReviewRequest", checkId == null ? null : manualRequestMapper.findByCheckId(checkId));
        }
        return PageResp.of(rows, p, s, total);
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
            throw com.recruit.common.BizException.badRequest("搜索关键词不能超过 100 个字符");
        }
        return value;
    }

    // 方法说明：requestManualReview：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public JobJdCheckManualRequest requestManualReview(JobJdCheck check, String note, Long userId) {
        JobJdCheckManualRequest existing = manualRequestMapper.findByCheckId(check.getId());
        if (existing != null) {
            return existing;
        }
        String text = note == null ? null : note.trim();
        if (text != null && text.length() > 500) {
            throw com.recruit.common.BizException.badRequest("人工复核说明不能超过 500 字");
        }
        JobJdCheckManualRequest request = new JobJdCheckManualRequest();
        request.setCheckId(check.getId());
        request.setJobId(check.getJobId());
        request.setRequestedByUserId(userId);
        request.setNote(text == null || text.isEmpty() ? null : text);
        manualRequestMapper.insertRequest(request);
        JobJdCheckManualRequest saved = manualRequestMapper.findByCheckId(check.getId());
        return saved == null ? request : saved;
    }

    // 方法说明：autoPassed：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public boolean autoPassed(JobJdCheck check) {
        if (check == null) {
            return false;
        }
        Map<String, Object> result = parseResult(check.getResult());
        return result != null && Boolean.TRUE.equals(result.get("autoPassed"));
    }

    // 方法说明：isAdminApproved：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public boolean isAdminApproved(Long checkId) {
        if (checkId == null) {
            return false;
        }
        JobJdCheckAdminReview review = adminReviewMapper.findByCheckId(checkId);
        return review != null && "APPROVED".equals(review.getDecision());
    }

    // 方法说明：review：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public JobJdCheck review(Long checkId, String decision, String note, Long adminUserId) {
        JobJdCheck check = checkMapper.findById(checkId);
        if (check == null) {
            throw com.recruit.common.BizException.notFound("JD 检查记录不存在");
        }
        if (!"COMPLETED".equals(check.getStatus())) {
            throw com.recruit.common.BizException.conflict("检查完成后才能人工复核");
        }
        String normalized = decision == null ? "" : decision.trim().toUpperCase();
        if (!"APPROVED".equals(normalized) && !"REJECTED".equals(normalized)) {
            throw com.recruit.common.BizException.badRequest("复核结论仅支持 APPROVED / REJECTED");
        }
        String text = note == null ? null : note.trim();
        if (text != null && text.length() > 500) {
            throw com.recruit.common.BizException.badRequest("复核说明不能超过 500 字");
        }
        JobJdCheckAdminReview review = new JobJdCheckAdminReview();
        review.setCheckId(checkId);
        review.setDecision(normalized);
        review.setNote(text == null || text.isEmpty() ? null : text);
        review.setReviewedByUserId(adminUserId);
        adminReviewMapper.upsertReview(review);
        return check;
    }

    // 方法说明：confirmCount：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public int confirmCount(JobJdCheck check) {
        if (check == null) {
            return 0;
        }
        Map<String, Object> result = parseResult(check.getResult());
        if (result == null) {
            return 0;
        }
        return countLevel(result.get("complianceIssues"), "CONFIRM");
    }

    // 方法说明：isConfirmed：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public boolean isConfirmed(Long checkId) {
        return checkId != null && confirmationMapper.countByCheckId(checkId) > 0;
    }

    // 方法说明：confirm：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void confirm(JobJdCheck check, Long userId) {
        if (check == null) {
            return;
        }
        confirmationMapper.insertConfirmation(check.getId(), userId, "招聘者确认 CONFIRM 项后继续发布");
    }

    // 方法说明：contentHash：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public String contentHash(Job job, Company company) {
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("companyName", company == null ? null : company.getName());
        content.put("companyType", company == null ? null : company.getCompanyType());
        content.put("title", job.getTitle());
        content.put("description", job.getDescription());
        content.put("responsibilities", job.getResponsibilities());
        content.put("requirements", job.getRequirements());
        content.put("skills", job.getSkills());
        content.put("employmentType", job.getEmploymentType());
        content.put("contractSigner", job.getContractSigner());
        content.put("clientName", job.getClientName());
        content.put("workSiteType", job.getWorkSiteType());
        content.put("workMode", job.getWorkMode());
        content.put("city", job.getCity());
        content.put("salaryMin", job.getSalaryMin());
        content.put("salaryMax", job.getSalaryMax());
        content.put("benefits", job.getBenefits());
        try {
            String json = objectMapper.writeValueAsString(content);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(json.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("无法计算 JD 内容 hash", e);
        }
    }

    private int countBlocking(Object complianceIssues) {
        return countLevel(complianceIssues, "BLOCK");
    }

    private int countLevel(Object complianceIssues, String level) {
        if (!(complianceIssues instanceof List<?> list)) {
            return 0;
        }
        int count = 0;
        for (Object item : list) {
            if (item instanceof Map<?, ?> map && level.equals(String.valueOf(map.get("level")))) {
                count++;
            }
        }
        return count;
    }

    private Map<String, Object> parseResult(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(raw, new TypeReference<>() {
            });
        } catch (Exception e) {
            log.warn("Unable to parse stored JD check result: {}", e.getMessage());
            return Map.of("raw", raw);
        }
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
