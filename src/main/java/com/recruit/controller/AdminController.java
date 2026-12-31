/*
 * 文件说明：平台后台接口：仪表盘、企业认证、AI JD 复核、举报/申诉/处罚、字典、审计、平台账号、索引重建和数据清理。
 * 主要公开能力：dashboard、companies、verify、jdChecks、reviewJdCheck、reviewJdChecks、auditLogs、reports、reportDetail、resolve、secondReview、appeals、resolveAppeal、penalties、cleanupEvidence、cleanupConversations 等。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.controller;

import com.recruit.common.ApiResponse;
import com.recruit.common.BizException;
import com.recruit.common.PageResp;
import com.recruit.domain.Company;
import com.recruit.domain.DictionaryOption;
import com.recruit.dto.Dtos;
import com.recruit.security.AuthUser;
import com.recruit.security.SecurityUtils;
import com.recruit.service.AdminService;
import com.recruit.service.ConversationCleanupService;
import com.recruit.service.DictionaryAdminService;
import com.recruit.service.EvidenceRetentionService;
import com.recruit.service.ModerationService;
import com.recruit.service.PlatformPermissionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;
    private final ModerationService moderationService;
    private final EvidenceRetentionService evidenceRetentionService;
    private final DictionaryAdminService dictionaryAdminService;
    private final PlatformPermissionService platformPermissionService;
    private final ConversationCleanupService conversationCleanupService;

    public AdminController(AdminService adminService, ModerationService moderationService,
                           EvidenceRetentionService evidenceRetentionService,
                           DictionaryAdminService dictionaryAdminService,
                           PlatformPermissionService platformPermissionService,
                           ConversationCleanupService conversationCleanupService) {
        this.adminService = adminService;
        this.moderationService = moderationService;
        this.evidenceRetentionService = evidenceRetentionService;
        this.dictionaryAdminService = dictionaryAdminService;
        this.platformPermissionService = platformPermissionService;
        this.conversationCleanupService = conversationCleanupService;
    }

    // 方法说明：dashboard：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/dashboard")
    public ApiResponse<Map<String, Object>> dashboard() {
        return ApiResponse.ok(adminService.dashboard());
    }

    // 方法说明：companies：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/companies")
    public ApiResponse<PageResp<Map<String, Object>>> companies(
            @RequestParam(required = false) String companyName,
            @RequestParam(required = false) Long companyId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        requireModule(PlatformPermissionService.COMPANIES);
        return ApiResponse.ok(adminService.listCompanies(companyName, companyId, page, size));
    }

    // 方法说明：verify：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    @PostMapping("/companies/{id}/verify")
    public ApiResponse<Company> verify(@PathVariable Long id, @RequestBody Dtos.CompanyVerifyRequest req) {
        requireModule(PlatformPermissionService.COMPANIES);
        return ApiResponse.ok(adminService.verifyCompany(id, req, SecurityUtils.current()));
    }

    // 方法说明：jdChecks：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/jd-checks")
    public ApiResponse<PageResp<Map<String, Object>>> jdChecks(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String reviewState,
            @RequestParam(required = false) String companyName,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) String jobName,
            @RequestParam(required = false) Long jobId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        requireModule(PlatformPermissionService.JD_CHECKS);
        return ApiResponse.ok(adminService.listJdChecks(status, reviewState, companyName, companyId,
                jobName, jobId, page, size));
    }

    // 方法说明：reviewJdCheck：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/jd-checks/{id}/review")
    public ApiResponse<Map<String, Object>> reviewJdCheck(@PathVariable Long id,
                                                          @RequestBody Dtos.JdCheckReviewRequest req) {
        requireModule(PlatformPermissionService.JD_CHECKS);
        return ApiResponse.ok(adminService.reviewJdCheck(id, req, SecurityUtils.current()));
    }

    // 方法说明：reviewJdChecks：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/jd-checks/review-batch")
    public ApiResponse<Map<String, Object>> reviewJdChecks(@RequestBody Dtos.JdCheckBatchReviewRequest req) {
        requireModule(PlatformPermissionService.JD_CHECKS);
        return ApiResponse.ok(adminService.reviewJdChecks(req == null ? null : req.checkIds(),
                req == null ? null : req.decision(), req == null ? null : req.note(), SecurityUtils.current()));
    }

    // 方法说明：auditLogs：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/audit-logs")
    public ApiResponse<PageResp<Map<String, Object>>> auditLogs(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) Long targetId,
            @RequestParam(required = false) String actorKeyword,
            @RequestParam(required = false) String detailKeyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        requireModule(PlatformPermissionService.AUDIT_LOGS);
        return ApiResponse.ok(adminService.listAuditLogs(action, targetType, targetId, actorKeyword,
                detailKeyword, page, size));
    }

    // 方法说明：reports：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/reports")
    public ApiResponse<PageResp<Map<String, Object>>> reports(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String companyName,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) String jobName,
            @RequestParam(required = false) Long jobId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        requireModule(PlatformPermissionService.REPORTS);
        return ApiResponse.ok(moderationService.listReports(status, companyName, companyId, jobName, jobId,
                page, size));
    }

    // 方法说明：reportDetail：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/reports/{id}")
    public ApiResponse<Map<String, Object>> reportDetail(@PathVariable Long id) {
        requireModule(PlatformPermissionService.REPORTS);
        return ApiResponse.ok(moderationService.reportDetail(id));
    }

    // 方法说明：resolve：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    @PostMapping("/reports/{id}/resolve")
    public ApiResponse<Map<String, Object>> resolve(@PathVariable Long id,
                                                     @RequestBody Dtos.ResolveRequest req) {
        requireModule(PlatformPermissionService.REPORTS);
        return ApiResponse.ok(moderationService.resolveReport(id, req, SecurityUtils.current()));
    }

    // 方法说明：secondReview：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/reports/{id}/second-review")
    public ApiResponse<Map<String, Object>> secondReview(@PathVariable Long id,
                                                         @RequestBody Dtos.SecondReviewRequest req) {
        requireModule(PlatformPermissionService.REPORTS);
        return ApiResponse.ok(moderationService.secondReviewReport(id, req, SecurityUtils.current()));
    }

    // 方法说明：appeals：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/appeals")
    public ApiResponse<PageResp<Map<String, Object>>> appeals(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String companyName,
            @RequestParam(required = false) Long companyId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        requireModule(PlatformPermissionService.APPEALS);
        return ApiResponse.ok(moderationService.listAppeals(status, companyName, companyId, page, size));
    }

    // 方法说明：处理申诉：撤销处罚并恢复相关岗位或功能。
    @PostMapping("/appeals/{id}/resolve")
    public ApiResponse<Map<String, Object>> resolveAppeal(@PathVariable Long id,
                                                           @RequestBody Dtos.AppealResolveRequest req) {
        requireModule(PlatformPermissionService.APPEALS);
        return ApiResponse.ok(moderationService.resolveAppeal(id, req, SecurityUtils.current()));
    }

    // 方法说明：penalties：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/penalties")
    public ApiResponse<PageResp<Map<String, Object>>> penalties(
            @RequestParam(required = false) String companyName,
            @RequestParam(required = false) Long companyId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        requireModule(PlatformPermissionService.REPORTS);
        return ApiResponse.ok(moderationService.listPenalties(companyName, companyId, page, size));
    }

    // 方法说明：cleanupEvidence：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @PostMapping("/evidence/cleanup")
    public ApiResponse<Map<String, Object>> cleanupEvidence() {
        requireAdmin();
        return ApiResponse.ok(evidenceRetentionService.cleanup());
    }

    // 方法说明：cleanupConversations：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @PostMapping("/conversations/cleanup")
    public ApiResponse<Map<String, Object>> cleanupConversations() {
        requireAdmin();
        return ApiResponse.ok(conversationCleanupService.cleanup());
    }

    // 方法说明：dictionaries：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/dictionaries")
    public ApiResponse<List<DictionaryOption>> dictionaries() {
        requireAdmin();
        return ApiResponse.ok(dictionaryAdminService.listAll());
    }

    // 方法说明：createDictionaryOption：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @PostMapping("/dictionaries")
    public ApiResponse<DictionaryOption> createDictionaryOption(@RequestBody Dtos.DictionaryOptionRequest req) {
        requireAdmin();
        return ApiResponse.ok(dictionaryAdminService.create(req, SecurityUtils.current()));
    }

    // 方法说明：updateDictionaryOption：更新、同步或初始化对应数据；保持已有业务约束。
    @PutMapping("/dictionaries/{id}")
    public ApiResponse<DictionaryOption> updateDictionaryOption(@PathVariable Long id,
                                                                @RequestBody Dtos.DictionaryOptionUpdateRequest req) {
        requireAdmin();
        return ApiResponse.ok(dictionaryAdminService.update(id, req, SecurityUtils.current()));
    }

    // 方法说明：reindex：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/search/reindex")
    public ApiResponse<Map<String, Object>> reindex() {
        requireAdmin();
        return ApiResponse.ok(adminService.reindex());
    }

    // 方法说明：platformAccounts：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/users")
    public ApiResponse<PageResp<Map<String, Object>>> platformAccounts(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String nickname,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        requireAdmin();
        return ApiResponse.ok(adminService.listPlatformAccounts(userId, phone, nickname, page, size));
    }

    // 方法说明：createPlatformAccount：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @PostMapping("/users")
    public ApiResponse<Map<String, Object>> createPlatformAccount(@RequestBody Dtos.AdminAccountRequest req) {
        requireAdmin();
        return ApiResponse.ok(adminService.createPlatformAccount(req, SecurityUtils.current()));
    }

    // 方法说明：updatePlatformAccountStatus：更新、同步或初始化对应数据；保持已有业务约束。
    @PostMapping("/users/{id}/status")
    public ApiResponse<Map<String, Object>> updatePlatformAccountStatus(
            @PathVariable Long id, @RequestBody Dtos.PlatformAccountStatusRequest req) {
        requireAdmin();
        return ApiResponse.ok(adminService.updatePlatformAccountStatus(id,
                req == null ? null : req.active(), SecurityUtils.current()));
    }

    // 方法说明：resetPlatformPassword：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/users/{id}/password")
    public ApiResponse<Map<String, Object>> resetPlatformPassword(
            @PathVariable Long id, @RequestBody Dtos.PlatformPasswordResetRequest req) {
        requireAdmin();
        return ApiResponse.ok(adminService.resetPlatformPassword(id, req, SecurityUtils.current()));
    }

    // 方法说明：updatePlatformPermissions：更新、同步或初始化对应数据；保持已有业务约束。
    @PostMapping("/users/{id}/permissions")
    public ApiResponse<Map<String, Object>> updatePlatformPermissions(
            @PathVariable Long id, @RequestBody Dtos.AdminPermissionsRequest req) {
        requireAdmin();
        return ApiResponse.ok(adminService.updatePlatformPermissions(id, req, SecurityUtils.current()));
    }

    private void requireModule(String module) {
        AuthUser current = SecurityUtils.current();
        if (current == null || !platformPermissionService.has(current.userId(), module)) {
            throw BizException.forbidden("当前账号没有访问该审核模块的权限");
        }
    }

    private void requireAdmin() {
        AuthUser current = SecurityUtils.current();
        if (current == null || !"ADMIN".equals(current.role())) {
            throw BizException.forbidden("仅平台管理员可以执行该操作");
        }
    }
}
