/*
 * 文件说明：求职者接口：资料与偏好、简历版本、AI 解析、投递、收藏、反馈、撤回、面试改期。
 * 主要公开能力：readiness、profile、updateProfile、resume、updateResume、resumeVersions、createResumeVersion、renameResumeVersion、updateResumeVersionAttachment、setDefaultResumeVersion、deleteResumeVersion、resumeVersionDocument、saveResumeVersionDocument、parseResume、preferences、updatePreferences 等。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.controller;

import com.recruit.common.ApiResponse;
import com.recruit.domain.CandidateProfile;
import com.recruit.dto.Dtos;
import com.recruit.security.SecurityUtils;
import com.recruit.service.CandidateResumeService;
import com.recruit.service.CandidateService;
import com.recruit.service.InterviewService;
import com.recruit.service.JobFavoriteService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/candidate")
public class CandidateController {

    private final CandidateService candidateService;
    private final JobFavoriteService jobFavoriteService;
    private final InterviewService interviewService;
    private final CandidateResumeService candidateResumeService;

    public CandidateController(CandidateService candidateService, JobFavoriteService jobFavoriteService,
                               InterviewService interviewService, CandidateResumeService candidateResumeService) {
        this.candidateService = candidateService;
        this.jobFavoriteService = jobFavoriteService;
        this.interviewService = interviewService;
        this.candidateResumeService = candidateResumeService;
    }

    // 方法说明：readiness：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/readiness")
    public ApiResponse<Map<String, Object>> readiness() {
        return ApiResponse.ok(candidateService.readiness(SecurityUtils.current()));
    }

    // 方法说明：profile：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/profile")
    public ApiResponse<CandidateProfile> profile() {
        return ApiResponse.ok(candidateService.profile(SecurityUtils.current()));
    }

    // 方法说明：updateProfile：更新、同步或初始化对应数据；保持已有业务约束。
    @PutMapping("/profile")
    public ApiResponse<CandidateProfile> updateProfile(@RequestBody Dtos.CandidateProfileRequest req) {
        return ApiResponse.ok(candidateService.updateProfile(SecurityUtils.current(), req));
    }

    // 方法说明：resume：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/resume")
    public ApiResponse<Map<String, Object>> resume() {
        return ApiResponse.ok(candidateService.resumeDocument(SecurityUtils.current()));
    }

    // 方法说明：updateResume：更新、同步或初始化对应数据；保持已有业务约束。
    @PutMapping("/resume")
    public ApiResponse<Map<String, Object>> updateResume(@RequestBody Dtos.ResumeDocumentRequest req) {
        return ApiResponse.ok(candidateService.updateResumeDocument(SecurityUtils.current(), req));
    }

    // 方法说明：resumeVersions：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/resumes")
    public ApiResponse<List<Map<String, Object>>> resumeVersions() {
        return ApiResponse.ok(candidateResumeService.list(SecurityUtils.current()));
    }

    // 方法说明：createResumeVersion：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @PostMapping("/resumes")
    public ApiResponse<Map<String, Object>> createResumeVersion(@RequestBody Dtos.ResumeVersionCreateRequest req) {
        return ApiResponse.ok(candidateResumeService.create(SecurityUtils.current(), req));
    }

    // 方法说明：renameResumeVersion：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PutMapping("/resumes/{id}")
    public ApiResponse<Map<String, Object>> renameResumeVersion(@PathVariable Long id,
                                                                @RequestBody Dtos.ResumeVersionRenameRequest req) {
        return ApiResponse.ok(candidateResumeService.rename(SecurityUtils.current(), id, req));
    }

    // 方法说明：updateResumeVersionAttachment：更新、同步或初始化对应数据；保持已有业务约束。
    @PutMapping("/resumes/{id}/attachment")
    public ApiResponse<Map<String, Object>> updateResumeVersionAttachment(@PathVariable Long id,
                                                                          @RequestBody Dtos.ResumeVersionAttachmentRequest req) {
        return ApiResponse.ok(candidateResumeService.updateAttachment(SecurityUtils.current(), id, req));
    }

    // 方法说明：setDefaultResumeVersion：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/resumes/{id}/default")
    public ApiResponse<Map<String, Object>> setDefaultResumeVersion(@PathVariable Long id) {
        return ApiResponse.ok(candidateResumeService.setDefault(SecurityUtils.current(), id));
    }

    // 方法说明：deleteResumeVersion：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @DeleteMapping("/resumes/{id}")
    public ApiResponse<Map<String, Object>> deleteResumeVersion(@PathVariable Long id) {
        candidateResumeService.delete(SecurityUtils.current(), id);
        return ApiResponse.ok(Map.of("id", id));
    }

    // 方法说明：resumeVersionDocument：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/resumes/{id}/document")
    public ApiResponse<Map<String, Object>> resumeVersionDocument(@PathVariable Long id) {
        return ApiResponse.ok(candidateResumeService.document(SecurityUtils.current(), id));
    }

    // 方法说明：saveResumeVersionDocument：更新、同步或初始化对应数据；保持已有业务约束。
    @PutMapping("/resumes/{id}/document")
    public ApiResponse<Map<String, Object>> saveResumeVersionDocument(@PathVariable Long id,
                                                                      @RequestBody Dtos.ResumeDocumentRequest req) {
        return ApiResponse.ok(candidateResumeService.saveDocument(SecurityUtils.current(), id, req));
    }

    // 方法说明：解析简历：根据文本、附件或图片调用 AI，归一化并返回结构化字段。
    @PostMapping("/resume/parse")
    public ApiResponse<Map<String, Object>> parseResume(@RequestBody(required = false) Dtos.ResumeParseRequest req) {
        return ApiResponse.ok(candidateService.parseResume(SecurityUtils.current(), req));
    }

    // 方法说明：preferences：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/preferences")
    public ApiResponse<Map<String, Object>> preferences() {
        return ApiResponse.ok(candidateService.preferences(SecurityUtils.current()));
    }

    // 方法说明：updatePreferences：更新、同步或初始化对应数据；保持已有业务约束。
    @PutMapping("/preferences")
    public ApiResponse<Map<String, Object>> updatePreferences(@RequestBody Dtos.PreferenceRequest req) {
        return ApiResponse.ok(candidateService.updatePreferences(SecurityUtils.current(), req));
    }

    // 方法说明：投递岗位：校验资格、生成简历快照、创建会话并发送问候与在线简历。
    @PostMapping("/jobs/{jobId}/apply")
    public ApiResponse<Map<String, Object>> apply(@PathVariable Long jobId,
                                                   @RequestBody(required = false) Dtos.ApplyRequest req) {
        return ApiResponse.ok(candidateService.apply(jobId, req, SecurityUtils.current()));
    }

    // 方法说明：feedback：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/jobs/{jobId}/feedback")
    public ApiResponse<Map<String, Object>> feedback(@PathVariable Long jobId,
                                                      @RequestBody Dtos.FeedbackRequest req) {
        return ApiResponse.ok(candidateService.feedback(jobId, req, SecurityUtils.current()));
    }

    // 方法说明：favorite：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/jobs/{jobId}/favorite")
    public ApiResponse<Map<String, Object>> favorite(@PathVariable Long jobId) {
        return ApiResponse.ok(jobFavoriteService.favorite(SecurityUtils.current(), jobId));
    }

    // 方法说明：unfavorite：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @DeleteMapping("/jobs/{jobId}/favorite")
    public ApiResponse<Map<String, Object>> unfavorite(@PathVariable Long jobId) {
        return ApiResponse.ok(jobFavoriteService.unfavorite(SecurityUtils.current(), jobId));
    }

    // 方法说明：favorites：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/favorites")
    public ApiResponse<List<Map<String, Object>>> favorites() {
        return ApiResponse.ok(jobFavoriteService.list(SecurityUtils.current()));
    }

    // 方法说明：favoriteIds：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/favorites/ids")
    public ApiResponse<List<Long>> favoriteIds() {
        return ApiResponse.ok(jobFavoriteService.ids(SecurityUtils.current()));
    }

    // 方法说明：requestInterviewReschedule：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/interviews/{interviewId}/reschedule")
    public ApiResponse<Map<String, Object>> requestInterviewReschedule(@PathVariable Long interviewId,
                                                                         @RequestBody Dtos.InterviewRescheduleRequest req) {
        return ApiResponse.ok(interviewService.requestReschedule(interviewId, req, SecurityUtils.current()));
    }

    // 方法说明：applications：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/applications")
    public ApiResponse<List<Map<String, Object>>> applications() {
        return ApiResponse.ok(candidateService.applications(SecurityUtils.current()));
    }

    // 方法说明：撤回投递：更新申请状态，保留申请记录、聊天记录和简历快照。
    @PostMapping("/applications/{id}/withdraw")
    public ApiResponse<Map<String, Object>> withdraw(@PathVariable Long id) {
        return ApiResponse.ok(candidateService.withdraw(id, SecurityUtils.current()));
    }
}
