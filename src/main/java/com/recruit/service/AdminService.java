/*
 * 文件说明：后台业务服务：仪表盘统计、平台账号、审核员权限、举报/申诉/处罚和企业认证管理。
 * 主要公开能力：listJdChecks、reviewJdChecks、reviewJdCheck、listAuditLogs、listPlatformAccounts、createPlatformAccount、updatePlatformPermissions、updatePlatformAccountStatus、resetPlatformPassword、dashboard、listCompanies、verifyCompany、reindex。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import com.recruit.common.PageResp;
import com.recruit.common.PasswordPolicy;
import com.recruit.domain.Company;
import com.recruit.domain.CompanyVerification;
import com.recruit.domain.CompanyVerificationAssessment;
import com.recruit.domain.Job;
import com.recruit.domain.UserAccount;
import com.recruit.domain.JobJdCheck;
import com.recruit.dto.Dtos;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.CompanyVerificationAssessmentMapper;
import com.recruit.mapper.CompanyVerificationMapper;
import com.recruit.mapper.JobMapper;
import com.recruit.mapper.ModerationMapper;
import com.recruit.mapper.ReportMapper;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
public class AdminService {

    private final UserMapper userMapper;
    private final CompanyMapper companyMapper;
    private final JobMapper jobMapper;
    private final ReportMapper reportMapper;
    private final ModerationMapper moderationMapper;
    private final SearchIndexService searchIndexService;
    private final AuditService auditService;
    private final CompanyVerificationMapper companyVerificationMapper;
    private final CompanyVerificationAssessmentMapper assessmentMapper;
    private final NotificationService notificationService;
    private final JobJdCheckService jobJdCheckService;
    private final PasswordEncoder passwordEncoder;
    private final PlatformPermissionService platformPermissionService;

    public AdminService(UserMapper userMapper, CompanyMapper companyMapper, JobMapper jobMapper,
                        ReportMapper reportMapper, ModerationMapper moderationMapper,
                        SearchIndexService searchIndexService, AuditService auditService,
                        CompanyVerificationMapper companyVerificationMapper,
                        CompanyVerificationAssessmentMapper assessmentMapper,
                        NotificationService notificationService,
                        JobJdCheckService jobJdCheckService,
                        PasswordEncoder passwordEncoder,
                        PlatformPermissionService platformPermissionService) {
        this.userMapper = userMapper;
        this.companyMapper = companyMapper;
        this.jobMapper = jobMapper;
        this.reportMapper = reportMapper;
        this.moderationMapper = moderationMapper;
        this.searchIndexService = searchIndexService;
        this.auditService = auditService;
        this.companyVerificationMapper = companyVerificationMapper;
        this.assessmentMapper = assessmentMapper;
        this.notificationService = notificationService;
        this.jobJdCheckService = jobJdCheckService;
        this.passwordEncoder = passwordEncoder;
        this.platformPermissionService = platformPermissionService;
    }

    // 方法说明：listJdChecks：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public PageResp<Map<String, Object>> listJdChecks(String status, String reviewState,
                                                      String companyName, Long companyId,
                                                      String jobName, Long jobId,
                                                      int page, int size) {
        return jobJdCheckService.adminList(status, reviewState, companyName, companyId, jobName, jobId,
                page, size);
    }

    // 方法说明：reviewJdChecks：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> reviewJdChecks(List<Long> checkIds, String decision, String note, AuthUser admin) {
        if (checkIds == null || checkIds.isEmpty()) {
            throw BizException.badRequest("请选择要复核的检查记录");
        }
        if (checkIds.size() > 100) {
            throw BizException.badRequest("单次最多复核 100 条记录");
        }
        List<Long> ids = checkIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        int success = 0;
        List<Map<String, Object>> failed = new java.util.ArrayList<>();
        for (Long id : ids) {
            try {
                reviewJdCheck(id, new Dtos.JdCheckReviewRequest(decision, note), admin);
                success++;
            } catch (Exception e) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("checkId", id);
                item.put("message", e.getMessage());
                failed.add(item);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("successCount", success);
        result.put("failedCount", failed.size());
        result.put("failed", failed);
        return result;
    }

    // 方法说明：reviewJdCheck：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> reviewJdCheck(Long checkId, Dtos.JdCheckReviewRequest req, AuthUser admin) {
        if (req == null || req.decision() == null) {
            throw BizException.badRequest("缺少复核结论");
        }
        String decision = req.decision().trim().toUpperCase();
        JobJdCheck check = jobJdCheckService.review(checkId, decision, req.note(), admin.userId());
        Job job = jobMapper.findJobById(check.getJobId());
        auditService.log(admin.userId(), admin.role(), "JD_CHECK_REVIEW", "JOB", check.getJobId(),
                Map.of("checkId", checkId, "decision", decision, "note", req.note() == null ? "" : req.note()));
        if (job != null) {
            boolean approved = "APPROVED".equals(decision);
            String reviewNote = req.note() == null || req.note().isBlank() ? "" : " 平台说明：" + req.note().trim();
            notificationService.notifyAll(companyMapper.listRecruiterUserIdsByCompany(job.getCompanyId()),
                    "AI_CHECK", approved ? "AI JD 检查人工复核通过" : "AI JD 检查人工复核未通过",
                    "「" + job.getTitle() + "」" + (approved ? "已通过平台人工复核，可以重新发布。"
                            : "人工复核未通过，请修改岗位内容后重新检查。") + reviewNote,
                    "/recruiter");
        }
        return jobJdCheckService.view(check);
    }

    // 方法说明：listAuditLogs：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public PageResp<Map<String, Object>> listAuditLogs(String action, String targetType, Long targetId,
                                                       String actorKeyword, String detailKeyword,
                                                       int page, int size) {
        return auditService.listRecent(action, targetType, targetId, actorKeyword, detailKeyword, page, size);
    }

    // 方法说明：listPlatformAccounts：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public PageResp<Map<String, Object>> listPlatformAccounts(Long userId, String phone, String nickname,
                                                              int page, int size) {
        int p = Math.max(1, Math.min(page, 1_000_000));
        int s = Math.min(Math.max(size, 1), 100);
        String safePhone = normalizeKeyword(phone);
        String safeNickname = normalizeKeyword(nickname);
        long total = userMapper.countPlatformAccounts(userId, safePhone, safeNickname);
        List<Map<String, Object>> rows = userMapper.listPlatformAccountsPaged(userId, safePhone, safeNickname,
                (p - 1) * s, s);
        for (Map<String, Object> row : rows) {
            String userType = String.valueOf(row.get("userType"));
            Object raw = row.remove("auditorPermissions");
            if ("ADMIN".equals(userType)) {
                row.put("permissions", PlatformPermissionService.ALL);
            } else {
                row.put("permissions", platformPermissionService.parse(raw == null ? null : String.valueOf(raw)));
            }
        }
        return PageResp.of(rows, p, s, total);
    }

    // 方法说明：createPlatformAccount：创建或提交对应业务数据；参数校验和副作用见方法实现。
    public Map<String, Object> createPlatformAccount(Dtos.AdminAccountRequest req, AuthUser admin) {
        if (req == null || req.phone() == null || !req.phone().trim().matches("^1[3-9]\\d{9}$")) {
            throw BizException.badRequest("请输入正确的手机号");
        }
        String userType = req.userType() == null ? "" : req.userType().trim().toUpperCase();
        if (!"ADMIN".equals(userType) && !"AUDITOR".equals(userType)) {
            throw BizException.badRequest("仅支持创建管理员或审核员账号");
        }
        PasswordPolicy.requireStrong(req.password());
        String phone = req.phone().trim();
        if (userMapper.findUserByPhone(phone) != null) {
            throw BizException.conflict("手机号已存在");
        }
        UserAccount user = new UserAccount();
        user.setPhone(phone);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        String nickname = req.nickname() == null || req.nickname().isBlank()
                ? ("AUDITOR".equals(userType) ? "平台审核员" : "平台管理员") : req.nickname().trim();
        if (nickname.length() > 50) {
            throw BizException.badRequest("昵称最多 50 个字符");
        }
        user.setNickname(nickname);
        user.setUserType(userType);
        user.setAuditorPermissions("AUDITOR".equals(userType)
                ? platformPermissionService.serialize(platformPermissionService.normalize(req.permissions()))
                : null);
        user.setStatus("ACTIVE");
        userMapper.insertUser(user);
        auditService.log(admin.userId(), admin.role(), "PLATFORM_ACCOUNT_CREATE", "USER", user.getId(),
                Map.of("userType", userType, "phone", phone));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", user.getId());
        result.put("phone", phone);
        result.put("nickname", nickname);
        result.put("userType", userType);
        result.put("status", "ACTIVE");
        return result;
    }

    // 方法说明：updatePlatformPermissions：更新、同步或初始化对应数据；保持已有业务约束。
    public Map<String, Object> updatePlatformPermissions(Long userId, Dtos.AdminPermissionsRequest req, AuthUser admin) {
        UserAccount target = userId == null ? null : userMapper.findUserById(userId);
        if (target == null || !"AUDITOR".equals(target.getUserType())) {
            throw BizException.notFound("平台审核员账号不存在");
        }
        List<String> permissions = platformPermissionService.normalize(req == null ? null : req.permissions());
        userMapper.updateAuditorPermissions(userId, platformPermissionService.serialize(permissions));
        auditService.log(admin.userId(), admin.role(), "PLATFORM_ACCOUNT_PERMISSIONS", "USER", userId,
                Map.of("permissions", permissions));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", userId);
        result.put("permissions", permissions);
        return result;
    }

    // 方法说明：updatePlatformAccountStatus：更新、同步或初始化对应数据；保持已有业务约束。
    public Map<String, Object> updatePlatformAccountStatus(Long userId, Boolean active, AuthUser admin) {
        if (userId == null || active == null) {
            throw BizException.badRequest("缺少账号或状态参数");
        }
        UserAccount target = userMapper.findUserById(userId);
        if (target == null || !Set.of("ADMIN", "AUDITOR").contains(target.getUserType())) {
            throw BizException.notFound("平台账号不存在");
        }
        if (java.util.Objects.equals(target.getId(), admin.userId())) {
            throw BizException.badRequest("不能停用自己的账号");
        }
        if (!active && "ADMIN".equals(target.getUserType())) {
            long activeAdmins = userMapper.listPlatformAccounts().stream()
                    .filter(row -> "ADMIN".equals(String.valueOf(row.get("userType")))
                            && "ACTIVE".equals(String.valueOf(row.get("status"))))
                    .count();
            if (activeAdmins <= 1) {
                throw BizException.conflict("至少保留一个启用中的平台管理员");
            }
        }
        String status = active ? "ACTIVE" : "DISABLED";
        userMapper.updateUserStatus(userId, status);
        if (!active) {
            userMapper.upsertTokenInvalidBefore(userId, System.currentTimeMillis());
        }
        auditService.log(admin.userId(), admin.role(), active ? "PLATFORM_ACCOUNT_ENABLE" : "PLATFORM_ACCOUNT_DISABLE",
                "USER", userId, Map.of("status", status));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", userId);
        result.put("status", status);
        return result;
    }

    // 方法说明：resetPlatformPassword：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> resetPlatformPassword(Long userId, Dtos.PlatformPasswordResetRequest req, AuthUser admin) {
        if (userId == null || req == null || req.password() == null) {
            throw BizException.badRequest("缺少新密码");
        }
        if (java.util.Objects.equals(userId, admin.userId())) {
            throw BizException.badRequest("请到账号安全页面修改自己的密码");
        }
        UserAccount target = userMapper.findUserById(userId);
        if (target == null || !Set.of("ADMIN", "AUDITOR").contains(target.getUserType())) {
            throw BizException.notFound("平台账号不存在");
        }
        PasswordPolicy.requireStrong(req.password());
        userMapper.updatePassword(userId, passwordEncoder.encode(req.password()));
        userMapper.upsertTokenInvalidBefore(userId, System.currentTimeMillis());
        auditService.log(admin.userId(), admin.role(), "PLATFORM_ACCOUNT_PASSWORD_RESET", "USER", userId,
                Map.of("passwordReset", true));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", userId);
        result.put("passwordReset", true);
        return result;
    }

    // 方法说明：dashboard：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> dashboard() {
        long pendingCompanies = companyMapper.countPendingCompanies();
        long activePenalties = moderationMapper.countActivePenalties();
        long pendingAppeals = moderationMapper.countAppeals("PENDING", null, null);
        long pendingReports = reportMapper.countReports("SUBMITTED")
                + reportMapper.countReports("AI_REVIEWING")
                + reportMapper.countReports("HUMAN_REVIEW")
                + reportMapper.countReports("AUTO_ACTIONED")
                + reportMapper.countReports("AWAITING_SECOND_REVIEW");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("users", userMapper.countUsers());
        result.put("companies", companyMapper.countCompanies());
        result.put("pendingCompanies", pendingCompanies);
        result.put("jobs", jobMapper.countJobs());
        result.put("publishedJobs", jobMapper.countPublishedJobs());
        result.put("pendingReports", pendingReports);
        result.put("activePenalties", activePenalties);
        result.put("pendingAppeals", pendingAppeals);
        return result;
    }

    // 方法说明：listCompanies：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public PageResp<Map<String, Object>> listCompanies(String companyName, Long companyId, int page, int size) {
        int p = Math.max(1, Math.min(page, 1_000_000));
        int s = Math.min(Math.max(size, 1), 100);
        String safeCompanyName = normalizeKeyword(companyName);
        long total = companyMapper.countCompaniesFiltered(safeCompanyName, companyId);
        List<Map<String, Object>> companies = companyMapper.listCompaniesPaged(safeCompanyName, companyId,
                (p - 1) * s, s);
        for (Map<String, Object> company : companies) {
            Object id = company.get("companyId");
            if (id instanceof Number n) {
                CompanyVerification verification = companyVerificationMapper.findLatestByCompany(n.longValue());
                company.put("verification", verification);
                CompanyVerificationAssessment assessment = verification == null ? null
                        : assessmentMapper.findByVerificationId(verification.getId());
                company.put("assessment", assessment);
            }
        }
        return PageResp.of(companies, p, s, total);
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

    // 方法说明：verifyCompany：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public Company verifyCompany(Long companyId, Dtos.CompanyVerifyRequest req, AuthUser admin) {
        Company company = companyMapper.findCompanyById(companyId);
        if (company == null) {
            throw BizException.notFound("企业不存在");
        }
        if (req == null || req.verified() == null) {
            throw BizException.badRequest("缺少审核结果");
        }
        if (company.getArchivedAt() != null) {
            throw BizException.conflict("企业已归档，不能再进行认证审核");
        }
        String status = req.verified() ? "VERIFIED" : "REJECTED";
        LocalDateTime now = LocalDateTime.now();
        companyMapper.updateVerification(companyId, status, req.verified() ? now : null);
        CompanyVerification latest = companyVerificationMapper.findLatestByCompany(companyId);
        if (latest != null && "PENDING".equals(latest.getStatus())) {
            companyVerificationMapper.updateReview(latest.getId(), req.verified() ? "APPROVED" : "REJECTED",
                    admin.userId(), req.note(), now);
        }
        auditService.log(admin.userId(), admin.role(), "COMPANY_VERIFY", "COMPANY", companyId,
                Map.of("status", status, "note", req.note() == null ? "" : req.note()));
        String title = req.verified() ? "企业认证通过" : "企业认证被驳回";
        String content = req.verified() ? "企业已通过平台认证，可以发布岗位"
                : "认证被驳回" + (req.note() == null || req.note().isBlank() ? "" : "：" + req.note());
        notificationService.notifyAll(companyMapper.listRecruiterUserIdsByCompany(companyId), "VERIFICATION",
                title, content, "/recruiter/company");
        return companyMapper.findCompanyById(companyId);
    }

    // 方法说明：reindex：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> reindex() {
        searchIndexService.reindexAll();
        return Map.of("publishedJobs", jobMapper.countPublishedJobs());
    }
}
