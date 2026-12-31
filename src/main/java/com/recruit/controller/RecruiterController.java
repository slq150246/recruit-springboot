/*
 * 文件说明：招聘者接口：企业资料/团队/认证、岗位管理、投递管理、人才库、邀请和申诉。
 * 主要公开能力：dashboard、company、updateCompany、ocrLicense、companyTeam、createCompanyInvite、removeCompanyMember、activateCompanyMember、changeCompanyMemberRole、joinCompany、submitVerification、jobs、createJob、supplementCompanyAuthorization、deleteJob、requestManualReview 等。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.controller;

import com.recruit.common.ApiResponse;
import com.recruit.domain.Company;
import com.recruit.domain.Job;
import com.recruit.dto.Dtos;
import com.recruit.security.SecurityUtils;
import com.recruit.service.CandidateSearchService;
import com.recruit.service.CompanyLicenseOcrService;
import com.recruit.service.CompanyTeamService;
import com.recruit.service.InterviewService;
import com.recruit.service.JobAiService;
import com.recruit.service.JobService;
import com.recruit.service.ModerationService;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/recruiter")
public class RecruiterController {

    private final JobService jobService;
    private final ModerationService moderationService;
    private final JobAiService jobAiService;
    private final CandidateSearchService candidateSearchService;
    private final InterviewService interviewService;
    private final CompanyLicenseOcrService companyLicenseOcrService;
    private final CompanyTeamService companyTeamService;

    public RecruiterController(JobService jobService, ModerationService moderationService,
                               JobAiService jobAiService, CandidateSearchService candidateSearchService,
                               InterviewService interviewService, CompanyLicenseOcrService companyLicenseOcrService,
                               CompanyTeamService companyTeamService) {
        this.jobService = jobService;
        this.moderationService = moderationService;
        this.jobAiService = jobAiService;
        this.candidateSearchService = candidateSearchService;
        this.interviewService = interviewService;
        this.companyLicenseOcrService = companyLicenseOcrService;
        this.companyTeamService = companyTeamService;
    }

    // 方法说明：dashboard：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/dashboard")
    public ApiResponse<Map<String, Object>> dashboard(
            @RequestParam(required = false) String scope) {
        return ApiResponse.ok(jobService.dashboard(SecurityUtils.current(), scope));
    }

    // 方法说明：company：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/company")
    public ApiResponse<Map<String, Object>> company() {
        return ApiResponse.ok(jobService.companyInfo(SecurityUtils.current()));
    }

    // 方法说明：updateCompany：更新、同步或初始化对应数据；保持已有业务约束。
    @PutMapping("/company")
    public ApiResponse<Company> updateCompany(@RequestBody Dtos.CompanyProfileRequest req) {
        return ApiResponse.ok(jobService.updateCompanyProfile(req, SecurityUtils.current()));
    }

    // 方法说明：ocrLicense：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/company/license/ocr")
    public ApiResponse<Map<String, Object>> ocrLicense(@RequestBody Dtos.FileOcrRequest req) {
        return ApiResponse.ok(companyLicenseOcrService.ocr(req == null ? null : req.fileId(), SecurityUtils.current()));
    }

    // 方法说明：companyTeam：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/company/team")
    public ApiResponse<Map<String, Object>> companyTeam() {
        return ApiResponse.ok(companyTeamService.team(SecurityUtils.current()));
    }

    // 方法说明：createCompanyInvite：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @PostMapping("/company/invites")
    public ApiResponse<com.recruit.domain.CompanyInvite> createCompanyInvite() {
        return ApiResponse.ok(companyTeamService.createInvite(SecurityUtils.current()));
    }

    // 方法说明：removeCompanyMember：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @DeleteMapping("/company/team/{userId}")
    public ApiResponse<Map<String, Object>> removeCompanyMember(
            @PathVariable Long userId,
            @RequestBody(required = false) Dtos.MemberRemoveRequest req) {
        companyTeamService.removeMember(SecurityUtils.current(), userId,
                req == null ? null : req.handoverUserId());
        return ApiResponse.ok(Map.of("userId", userId, "status", "REMOVED"));
    }

    // 方法说明：activateCompanyMember：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/company/team/{userId}/activate")
    public ApiResponse<Map<String, Object>> activateCompanyMember(@PathVariable Long userId) {
        companyTeamService.activateMember(SecurityUtils.current(), userId);
        return ApiResponse.ok(Map.of("userId", userId, "status", "ACTIVE"));
    }

    // 方法说明：changeCompanyMemberRole：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/company/team/{userId}/admin")
    public ApiResponse<Map<String, Object>> changeCompanyMemberRole(
            @PathVariable Long userId,
            @RequestBody Dtos.MemberRoleRequest req) {
        if (req == null || req.admin() == null) {
            throw com.recruit.common.BizException.badRequest("缺少角色设置");
        }
        companyTeamService.changeRole(SecurityUtils.current(), userId, req.admin());
        return ApiResponse.ok(Map.of("userId", userId, "companyAdmin", req.admin()));
    }

    // 方法说明：joinCompany：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/company/join")
    public ApiResponse<Map<String, Object>> joinCompany(@RequestBody Dtos.JoinCompanyRequest req) {
        return ApiResponse.ok(companyTeamService.joinCompany(SecurityUtils.current(),
                req == null ? null : req.inviteCode()));
    }

    // 方法说明：submitVerification：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @PostMapping("/company/verification")
    public ApiResponse<Map<String, Object>> submitVerification(@RequestBody Dtos.CompanyVerificationRequest req) {
        return ApiResponse.ok(jobService.submitCompanyVerification(req, SecurityUtils.current()));
    }

    // 方法说明：jobs：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/jobs")
    public ApiResponse<Map<String, Object>> jobs(
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String employmentType,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(jobService.listJobCards(SecurityUtils.current(), scope, keyword, status,
                city, employmentType, page, size));
    }

    // 方法说明：createJob：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @PostMapping("/jobs")
    public ApiResponse<Job> createJob(@RequestBody Dtos.JobRequest req) {
        return ApiResponse.ok(jobService.createJob(req, SecurityUtils.current()));
    }

    // 方法说明：supplementCompanyAuthorization：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/company/verification/authorization")
    public ApiResponse<Map<String, Object>> supplementCompanyAuthorization(
            @RequestBody(required = false) Dtos.CompanyVerificationSupplementRequest req) {
        return ApiResponse.ok(jobService.supplementCompanyAuthorization(req, SecurityUtils.current()));
    }

    // 方法说明：删除岗位：校验投递关系，清理关联数据与搜索索引。
    @DeleteMapping("/jobs/{id}")
    public ApiResponse<Map<String, Object>> deleteJob(@PathVariable Long id) {
        return ApiResponse.ok(jobService.deleteJob(id, SecurityUtils.current()));
    }

    // 方法说明：requestManualReview：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/jobs/{id}/ai/jd-check/manual-review")
    public ApiResponse<Map<String, Object>> requestManualReview(@PathVariable Long id,
                                                               @RequestBody(required = false) Dtos.ManualReviewRequest req) {
        return ApiResponse.ok(jobService.requestManualReview(id, req == null ? null : req.note(), SecurityUtils.current()));
    }

    // 方法说明：latestJobJd：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/jobs/{id}/ai/jd-check/latest")
    public ApiResponse<Map<String, Object>> latestJobJd(@PathVariable Long id) {
        return ApiResponse.ok(jobService.latestJdCheck(id, SecurityUtils.current()));
    }

    // 方法说明：更新岗位：校验状态、权限和字段后保存。
    @PutMapping("/jobs/{id}")
    public ApiResponse<Job> updateJob(@PathVariable Long id, @RequestBody Dtos.JobRequest req) {
        return ApiResponse.ok(jobService.updateJob(id, req, SecurityUtils.current()));
    }

    // 方法说明：发布岗位：执行发布状态流转，必要时触发审核与搜索索引。
    @PostMapping("/jobs/{id}/publish")
    public ApiResponse<Map<String, Object>> publishJob(@PathVariable Long id) {
        return ApiResponse.ok(jobService.publishJob(id, SecurityUtils.current()));
    }

    // 方法说明：jobMembers：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/jobs/{id}/members")
    public ApiResponse<Map<String, Object>> jobMembers(@PathVariable Long id) {
        return ApiResponse.ok(jobService.jobMembers(id, SecurityUtils.current()));
    }

    // 方法说明：updateJobMembers：更新、同步或初始化对应数据；保持已有业务约束。
    @PutMapping("/jobs/{id}/members")
    public ApiResponse<Map<String, Object>> updateJobMembers(@PathVariable Long id,
                                                             @RequestBody Dtos.JobMembersRequest req) {
        return ApiResponse.ok(jobService.updateJobMembers(id, req, SecurityUtils.current()));
    }

    // 方法说明：copyJob：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/jobs/{id}/copy")
    public ApiResponse<Job> copyJob(@PathVariable Long id) {
        return ApiResponse.ok(jobService.copyJob(id, SecurityUtils.current()));
    }

    // 方法说明：renew：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/jobs/{id}/renew")
    public ApiResponse<Map<String, Object>> renew(@PathVariable Long id) {
        return ApiResponse.ok(jobService.renewJob(id, SecurityUtils.current()));
    }

    // 方法说明：close：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/jobs/{id}/close")
    public ApiResponse<Map<String, Object>> close(@PathVariable Long id,
                                                   @RequestBody(required = false) Dtos.CloseJobRequest req) {
        return ApiResponse.ok(jobService.closeJob(id, SecurityUtils.current(), req));
    }

    // 方法说明：health：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/jobs/{id}/health")
    public ApiResponse<Map<String, Object>> health(@PathVariable Long id) {
        return ApiResponse.ok(jobService.health(id, SecurityUtils.current()));
    }

    // 方法说明：searchCandidates：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    @GetMapping("/candidates")
    public ApiResponse<Map<String, Object>> searchCandidates(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) Double minWorkYears,
            @RequestParam(required = false) Double maxWorkYears,
            @RequestParam(required = false) String education,
            @RequestParam(required = false) String skill,
            @RequestParam(defaultValue = "false") boolean onlyFavorites,
            @RequestParam(required = false) Long jobId,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(candidateSearchService.search(SecurityUtils.current(), keyword, city,
                minWorkYears, maxWorkYears, education, skill, onlyFavorites, jobId, sort, page, size));
    }

    // 方法说明：candidateDetail：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/candidates/{candidateId}")
    public ApiResponse<Map<String, Object>> candidateDetail(@PathVariable Long candidateId,
                                                            @RequestParam(required = false) Long jobId) {
        return ApiResponse.ok(candidateSearchService.detail(SecurityUtils.current(), candidateId, jobId));
    }

    // 方法说明：favoriteCandidate：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/candidates/{candidateId}/favorite")
    public ApiResponse<Map<String, Object>> favoriteCandidate(@PathVariable Long candidateId) {
        return ApiResponse.ok(candidateSearchService.setFavorite(SecurityUtils.current(), candidateId, true));
    }

    // 方法说明：unfavoriteCandidate：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @DeleteMapping("/candidates/{candidateId}/favorite")
    public ApiResponse<Map<String, Object>> unfavoriteCandidate(@PathVariable Long candidateId) {
        return ApiResponse.ok(candidateSearchService.setFavorite(SecurityUtils.current(), candidateId, false));
    }

    // 方法说明：markCandidate：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PutMapping("/candidates/{candidateId}/mark")
    public ApiResponse<Map<String, Object>> markCandidate(@PathVariable Long candidateId,
                                                          @RequestBody Dtos.CandidateMarkRequest req) {
        return ApiResponse.ok(candidateSearchService.saveMark(SecurityUtils.current(), candidateId,
                req == null ? null : req.favorite(), req == null ? null : req.tags(), req == null ? null : req.note()));
    }

    // 方法说明：inviteCandidatesBatch：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/candidates/invite-batch")
    public ApiResponse<Map<String, Object>> inviteCandidatesBatch(@RequestBody Dtos.CandidateBatchInviteRequest req) {
        return ApiResponse.ok(candidateSearchService.inviteBatch(SecurityUtils.current(),
                req == null ? null : req.candidateIds(), req == null ? null : req.jobId(),
                req == null ? null : req.message()));
    }

    // 方法说明：inviteCandidate：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/candidates/{candidateId}/invite")
    public ApiResponse<Map<String, Object>> inviteCandidate(@PathVariable Long candidateId,
                                                             @RequestBody Dtos.CandidateInviteRequest req) {
        return ApiResponse.ok(candidateSearchService.invite(SecurityUtils.current(), candidateId,
                req == null ? null : req.jobId(), req == null ? null : req.message()));
    }

    // 方法说明：resolveInterviewReschedule：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    @PostMapping("/interview-reschedules/{id}/resolve")
    public ApiResponse<Map<String, Object>> resolveInterviewReschedule(@PathVariable Long id,
                                                                        @RequestBody Dtos.InterviewRescheduleResolveRequest req) {
        return ApiResponse.ok(interviewService.resolveReschedule(id, req, SecurityUtils.current()));
    }

    // 方法说明：applicationDetail：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/applications/{id}")
    public ApiResponse<Map<String, Object>> applicationDetail(@PathVariable Long id) {
        return ApiResponse.ok(jobService.applicationDetail(id, SecurityUtils.current()));
    }

    // 方法说明：applications：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/applications")
    public ApiResponse<List<Map<String, Object>>> applications(@RequestParam(required = false) Long jobId) {
        return ApiResponse.ok(jobService.listApplications(SecurityUtils.current(), jobId));
    }

    // 方法说明：transition：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/applications/{id}/transition")
    public ApiResponse<Map<String, Object>> transition(@PathVariable Long id,
                                                        @RequestBody Dtos.TransitionRequest req) {
        return ApiResponse.ok(jobService.transitionApplication(id, req, SecurityUtils.current()));
    }

    // 方法说明：penalties：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/penalties")
    public ApiResponse<Map<String, Object>> penalties() {
        return ApiResponse.ok(jobService.penalties(SecurityUtils.current()));
    }

    // 方法说明：提交申诉：针对处罚记录创建申诉流程。
    @PostMapping("/appeals")
    public ApiResponse<Map<String, Object>> createAppeal(@RequestBody Dtos.AppealRequest req) {
        return ApiResponse.ok(moderationService.createAppeal(req, SecurityUtils.current()));
    }

    // 方法说明：appeals：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/appeals")
    public ApiResponse<List<Map<String, Object>>> appeals() {
        return ApiResponse.ok(moderationService.listAppealsByCompany(SecurityUtils.current()));
    }
}
