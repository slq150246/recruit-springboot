/*
 * 文件说明：请求 DTO 集合：注册、登录、岗位、简历、投递、举报、消息、面试等接口入参结构。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class Dtos {

    private Dtos() {
    }

    public record LoginRequest(String phone, String password) {
    }

    public record RegisterRequest(String phone, String password, String nickname,
                                  String userType, String companyName, String inviteCode,
                                  String companyMode, String smsCode, Boolean agreed) {
    }

    public record SmsCodeRequest(String phone, String purpose) {
    }

    public record PasswordResetRequest(String phone, String smsCode, String newPassword) {
    }

    public record PasswordChangeRequest(String oldPassword, String newPassword) {
    }

    public record AccountDeleteRequest(String password, String smsCode) {
    }

    public record PreferenceRequest(List<String> expectedTitles, List<String> expectedIndustries,
                                    List<String> cities, Integer salaryMin, Integer salaryMax,
                                    List<String> workModes, Boolean acceptOutsourcing,
                                    Boolean acceptDispatch, Boolean acceptHeadhunter,
                                    List<Long> excludeCompanyIds) {
    }

    public record JobRequest(String title, String positionName, String description, String responsibilities,
                             String requirements, List<String> skills, String industry,
                             String city, String district, String address, String workMode,
                             String employmentType, String contractSigner, String clientName,
                             String workSiteType, Integer salaryMin, Integer salaryMax,
                             Integer salaryMonths, Integer headcount, String education,
                             Integer experienceMin, Integer experienceMax,
                             List<String> benefits, Boolean confirmDirect, Boolean publishNow) {
    }

    public record ApplyRequest(String coverLetter, Long versionId) {
    }

    public record CandidateInviteRequest(Long jobId, String message) {
    }

    public record CandidateMarkRequest(Boolean favorite, List<String> tags, String note) {
    }

    public record CandidateBatchInviteRequest(List<Long> candidateIds, Long jobId, String message) {
    }

    public record JdCheckReviewRequest(String decision, String note) {
    }

    public record ManualReviewRequest(String note) {
    }

    public record MemberRemoveRequest(Long handoverUserId) {
    }

    public record MemberRoleRequest(Boolean admin) {
    }

    public record JoinCompanyRequest(String inviteCode) {
    }

    public record JobMembersRequest(Long ownerRecruiterId, List<Long> collaboratorRecruiterIds) {
    }

    public record JdCheckBatchReviewRequest(List<Long> checkIds, String decision, String note) {
    }

    public record FeedbackRequest(String feedbackType, List<String> reasonCodes, String comment) {
    }

    public record ReportRequest(String targetType, Long targetId, String reasonType,
                                String description, List<Long> evidenceFileIds) {
    }

    public record ResolveRequest(String decision, String violationType, String note) {
    }

    public record TransitionRequest(String status, String note) {
    }

    public record AppealRequest(Long penaltyId, String reason) {
    }

    public record AppealResolveRequest(String decision, String note) {
    }

    public record SecondReviewRequest(String decision, String note) {
    }

    public record AdminAccountRequest(String phone, String password, String nickname, String userType,
                                      List<String> permissions) {
    }

    public record AdminPermissionsRequest(List<String> permissions) {
    }

    public record PlatformAccountStatusRequest(Boolean active) {
    }

    public record PlatformPasswordResetRequest(String password) {
    }

    public record DictionaryOptionRequest(String optionType, String category, String name,
                                          Integer sort, Boolean active) {
    }

    public record DictionaryOptionUpdateRequest(String category, Integer sort, Boolean active) {
    }

    public record CompanyVerifyRequest(Boolean verified, String note) {
    }

    public record CompanyProfileRequest(String name, String unifiedSocialCreditCode,
                                        String companyType, String industry, List<String> industries, String size,
                                        String city, String address, String website,
                                        String logoUrl, String description) {
    }

    public record CompanyVerificationSupplementRequest(Long authorizationFileId, String note) {
    }

    public record CompanyVerificationRequest(Long businessLicenseFileId, Long authorizationFileId,
                                             String note) {
    }

    public record CandidateProfileRequest(String realName, String currentCity, String education,
                                          String major, BigDecimal workYears, String currentTitle,
                                          String currentCompany, String jobIntent,
                                          List<String> skills, String resumeText,
                                          Long resumeFileId, String resumeVisibility,
                                          Boolean consentAi, Boolean consentSearch) {
    }

    public record ResumeParseRequest(String resumeText, Long resumeFileId, Boolean useAttachment) {
    }

    public record ResumeDocumentRequest(String title, String selfEvaluation,
                                        List<Map<String, Object>> education,
                                        List<Map<String, Object>> experience,
                                        List<Map<String, Object>> projects,
                                        List<Map<String, Object>> certificates) {
    }

    public record ResumeVersionCreateRequest(String name, Long copyFromVersionId) {
    }

    public record ResumeVersionRenameRequest(String name) {
    }

    public record ResumeVersionAttachmentRequest(Long fileId) {
    }

    public record ResumeSendRequest(Long versionId) {
    }

    public record FileOcrRequest(Long fileId) {
    }

    public record CloseJobRequest(String reason) {
    }

    public record MessageRequest(String content) {
    }

    public record InterviewCreateRequest(LocalDateTime scheduledAt, Integer durationMin,
                                         String locationType, String location, String note,
                                         Integer roundNo) {
    }

    public record InterviewUpdateRequest(String status, LocalDateTime scheduledAt,
                                         Integer durationMin, String locationType,
                                         String location, String note) {
    }

    public record InterviewRespondRequest(String decision) {
    }

    public record InterviewRescheduleRequest(LocalDateTime proposedAt, String reason) {
    }

    public record InterviewRescheduleResolveRequest(String decision) {
    }
}
