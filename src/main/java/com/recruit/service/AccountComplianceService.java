/*
 * 文件说明：账号合规服务：候选人/招聘者/平台账号注销时的匿名化、数据清理和会话失效。
 * 主要公开能力：exportCandidate、deleteCandidateAccount、deleteRecruiterAccount、deletePlatformAccount。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import com.recruit.domain.CandidatePreference;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.CandidateResumeVersion;
import com.recruit.domain.JobApplication;
import com.recruit.domain.RecruiterProfile;
import com.recruit.domain.UserAccount;
import com.recruit.mapper.AccountComplianceMapper;
import com.recruit.mapper.ApplicationMapper;
import com.recruit.mapper.CandidateResumeVersionMapper;
import com.recruit.mapper.CompanyInviteMapper;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.ConversationMapper;
import com.recruit.mapper.FileMapper;
import com.recruit.mapper.InterviewMapper;
import com.recruit.mapper.JobCollaboratorMapper;
import com.recruit.mapper.JobFavoriteMapper;
import com.recruit.mapper.JobMapper;
import com.recruit.mapper.MessageMapper;
import com.recruit.mapper.NotificationMapper;
import com.recruit.mapper.ReportMapper;
import com.recruit.mapper.TeamHandoverMapper;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class AccountComplianceService {

    private final UserMapper userMapper;
    private final CandidateResumeVersionMapper resumeVersionMapper;
    private final ApplicationMapper applicationMapper;
    private final InterviewMapper interviewMapper;
    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final JobFavoriteMapper jobFavoriteMapper;
    private final NotificationMapper notificationMapper;
    private final ReportMapper reportMapper;
    private final JobMapper jobMapper;
    private final FileMapper fileMapper;
    private final AccountComplianceMapper complianceMapper;
    private final FileStorageService fileStorageService;
    private final AuditService auditService;
    private final CompanyMapper companyMapper;
    private final TeamHandoverMapper teamHandoverMapper;
    private final CompanyInviteMapper companyInviteMapper;
    private final JobCollaboratorMapper jobCollaboratorMapper;
    private final OutboxService outboxService;

    public AccountComplianceService(UserMapper userMapper, CandidateResumeVersionMapper resumeVersionMapper,
                                    ApplicationMapper applicationMapper, InterviewMapper interviewMapper,
                                    ConversationMapper conversationMapper, MessageMapper messageMapper,
                                    JobFavoriteMapper jobFavoriteMapper, NotificationMapper notificationMapper,
                                    ReportMapper reportMapper, JobMapper jobMapper, FileMapper fileMapper,
                                    AccountComplianceMapper complianceMapper,
                                    FileStorageService fileStorageService, AuditService auditService,
                                    CompanyMapper companyMapper, TeamHandoverMapper teamHandoverMapper,
                                    CompanyInviteMapper companyInviteMapper,
                                    JobCollaboratorMapper jobCollaboratorMapper, OutboxService outboxService) {
        this.userMapper = userMapper;
        this.resumeVersionMapper = resumeVersionMapper;
        this.applicationMapper = applicationMapper;
        this.interviewMapper = interviewMapper;
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.jobFavoriteMapper = jobFavoriteMapper;
        this.notificationMapper = notificationMapper;
        this.reportMapper = reportMapper;
        this.jobMapper = jobMapper;
        this.fileMapper = fileMapper;
        this.complianceMapper = complianceMapper;
        this.fileStorageService = fileStorageService;
        this.auditService = auditService;
        this.companyMapper = companyMapper;
        this.teamHandoverMapper = teamHandoverMapper;
        this.companyInviteMapper = companyInviteMapper;
        this.jobCollaboratorMapper = jobCollaboratorMapper;
        this.outboxService = outboxService;
    }

    // 方法说明：exportCandidate：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> exportCandidate(AuthUser user) {
        if (user == null || user.candidateId() == null) {
            throw BizException.forbidden("仅求职者可使用个人数据导出");
        }
        UserAccount account = userMapper.findUserById(user.userId());
        CandidateProfile profile = userMapper.findCandidateByUserId(user.userId());
        if (account == null || profile == null) {
            throw BizException.notFound("账号数据不存在");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("exportedAt", LocalDateTime.now());
        result.put("account", accountView(account));
        result.put("profile", profile);
        result.put("resumeVersions", resumeVersionMapper.listByCandidate(profile.getId()));
        result.put("preferences", preferenceView(userMapper.findPreferenceByCandidateId(profile.getId())));
        result.put("applications", applicationExport(profile.getId()));
        result.put("interviews", interviewMapper.listByCandidate(profile.getId()));
        result.put("conversations", conversationExport(profile.getId(), user.userId()));
        result.put("favoriteJobIds", jobFavoriteMapper.listJobIds(profile.getId()));
        result.put("notifications", notificationMapper.listByUser(user.userId(), 500));
        result.put("reports", reportMapper.listMyReports(user.userId()));
        List<Map<String, Object>> files = new ArrayList<>();
        for (var file : fileMapper.listResumeFilesByOwner(user.userId())) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("fileId", file.getId());
            item.put("originalName", file.getOriginalName());
            item.put("fileType", file.getFileType());
            item.put("sizeBytes", file.getSizeBytes());
            files.add(item);
        }
        result.put("resumeFiles", files);
        auditService.log(user.userId(), user.role(), "DATA_EXPORT", "USER", user.userId(), Map.of());
        return result;
    }

    // 方法说明：deleteCandidateAccount：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @Transactional
    public void deleteCandidateAccount(AuthUser user) {
        if (user == null || user.candidateId() == null) {
            throw BizException.forbidden("仅求职者可使用自助注销");
        }
        UserAccount account = userMapper.findUserById(user.userId());
        CandidateProfile profile = userMapper.findCandidateByUserId(user.userId());
        if (account == null || profile == null) {
            throw BizException.notFound("账号数据不存在");
        }
        Long candidateId = profile.getId();
        Long userId = account.getId();

        complianceMapper.deleteMessagesByCandidate(candidateId);
        complianceMapper.deleteConversationsByCandidate(candidateId);
        complianceMapper.deleteResumeVersionsByCandidate(candidateId);
        complianceMapper.deletePreferencesByCandidate(candidateId);
        complianceMapper.deleteFavoritesByCandidate(candidateId);
        complianceMapper.deleteNotificationsByUserId(userId);
        complianceMapper.deleteCandidateFeedbackByCandidate(candidateId);
        complianceMapper.deleteRecruiterMarksByCandidate(candidateId);
        complianceMapper.clearApplicationSnapshotsByCandidate(candidateId);
        complianceMapper.clearInterviewNotesByCandidate(candidateId);
        complianceMapper.deleteInterviewRemindersByCandidate(candidateId);
        complianceMapper.deleteInterviewReschedulesByCandidate(candidateId);
        complianceMapper.deleteUserConsent(userId);
        complianceMapper.deleteAuthState(userId);

        profile.setRealName("已注销用户");
        profile.setCurrentCity(null);
        profile.setEducation(null);
        profile.setMajor(null);
        profile.setWorkYears(null);
        profile.setCurrentTitle(null);
        profile.setCurrentCompany(null);
        profile.setJobIntent(null);
        profile.setSkills(null);
        profile.setResumeFileId(null);
        profile.setResumeText(null);
        profile.setResumeJson(null);
        profile.setResumeVisibility("PRIVATE");
        profile.setConsentAiAt(null);
        profile.setConsentSearchAt(null);
        profile.setCompleteness(0);
        profile.setLastActiveAt(null);
        userMapper.updateCandidateProfile(profile);

        fileStorageService.deleteResumeFilesByOwner(userId);
        userMapper.anonymizeUser(userId, "deleted_" + userId, "已注销用户");
        auditService.log(userId, user.role(), "ACCOUNT_DELETE", "USER", userId, Map.of());
    }

    // 方法说明：deleteRecruiterAccount：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @Transactional
    public void deleteRecruiterAccount(AuthUser user) {
        if (user == null || user.userId() == null) {
            throw BizException.unauthorized("未登录");
        }
        UserAccount account = userMapper.findUserById(user.userId());
        RecruiterProfile current = companyMapper.findRecruiterByUserId(user.userId());
        if (account == null || current == null) {
            throw BizException.notFound("招聘者账号数据不存在");
        }
        Long companyId = current.getCompanyId();
        List<Map<String, Object>> members = companyMapper.listTeamMembers(companyId);
        List<Map<String, Object>> activeOthers = members.stream()
                .filter(member -> !Objects.equals(user.userId(), asLong(member.get("userId")))
                        && "ACTIVE".equals(String.valueOf(member.get("status"))))
                .toList();
        List<Map<String, Object>> pendingOthers = members.stream()
                .filter(member -> !Objects.equals(user.userId(), asLong(member.get("userId")))
                        && "PENDING".equals(String.valueOf(member.get("status"))))
                .toList();

        boolean companyClosed = false;
        Long handoverUserId = null;
        if (activeOthers.isEmpty()) {
            if (!pendingOthers.isEmpty()) {
                throw BizException.conflict("企业还有待激活成员，请先处理成员后再注销");
            }
            if (!Boolean.TRUE.equals(current.getIsCompanyAdmin())) {
                throw BizException.conflict("当前企业没有可交接的管理员，无法注销");
            }
            List<Long> jobIds = jobMapper.listJobIdsByCompany(companyId);
            LocalDateTime now = LocalDateTime.now();
            for (Long jobId : jobIds) {
                jobMapper.updateLifecycle(jobId, "CLOSED", now);
                outboxService.jobSync(jobId);
            }
            companyInviteMapper.revokeActiveByCompany(companyId);
            companyMapper.archiveCompany(companyId);
            companyClosed = true;
            auditService.log(user.userId(), user.role(), "COMPANY_CLOSE_BY_ACCOUNT_DELETE", "COMPANY", companyId,
                    Map.of("closedJobCount", jobIds.size()));
        } else {
            Map<String, Object> target = activeOthers.stream()
                    .filter(member -> isTrue(member.get("isCompanyAdmin")))
                    .findFirst().orElse(activeOthers.get(0));
            Long targetRecruiterId = asLong(target.get("recruiterId"));
            handoverUserId = asLong(target.get("userId"));
            if (!isTrue(target.get("isCompanyAdmin"))) {
                companyMapper.updateRecruiterAdmin(targetRecruiterId, true);
            }
            int jobs = teamHandoverMapper.reassignJobs(current.getId(), targetRecruiterId);
            int interviews = teamHandoverMapper.reassignInterviews(current.getId(), targetRecruiterId);
            int conversations = teamHandoverMapper.reassignConversations(current.getId(), targetRecruiterId);
            jobCollaboratorMapper.deleteByRecruiter(current.getId());
            auditService.log(user.userId(), user.role(), "RECRUITER_ACCOUNT_HANDOVER", "COMPANY", companyId,
                    Map.of("handoverUserId", handoverUserId, "jobs", jobs,
                            "interviews", interviews, "conversations", conversations));
        }

        complianceMapper.deleteNotificationsByUserId(account.getId());
        complianceMapper.deleteUserConsent(account.getId());
        complianceMapper.deleteAuthState(account.getId());
        companyMapper.anonymizeRecruiter(current.getId());
        userMapper.anonymizeUser(account.getId(), "deleted_" + account.getId(), "已注销用户");
        auditService.log(account.getId(), user.role(), "ACCOUNT_DELETE", "USER", account.getId(),
                Map.of("companyClosed", companyClosed, "handoverUserId", handoverUserId == null ? 0 : handoverUserId));
    }

    // 方法说明：deletePlatformAccount：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @Transactional
    public void deletePlatformAccount(AuthUser user) {
        if (user == null || user.userId() == null) {
            throw BizException.unauthorized("未登录");
        }
        UserAccount account = userMapper.findUserById(user.userId());
        if (account == null || !("ADMIN".equals(account.getUserType()) || "AUDITOR".equals(account.getUserType()))) {
            throw BizException.notFound("平台账号不存在");
        }
        if ("ADMIN".equals(account.getUserType())) {
            long activeAdmins = userMapper.listPlatformAccounts().stream()
                    .filter(row -> "ADMIN".equals(String.valueOf(row.get("userType")))
                            && "ACTIVE".equals(String.valueOf(row.get("status"))))
                    .count();
            if (activeAdmins <= 1) {
                throw BizException.conflict("平台至少保留一个启用中的管理员，当前不能注销");
            }
        }
        complianceMapper.deleteNotificationsByUserId(account.getId());
        complianceMapper.deleteUserConsent(account.getId());
        complianceMapper.deleteAuthState(account.getId());
        userMapper.anonymizeUser(account.getId(), "deleted_" + account.getId(), "已注销用户");
        auditService.log(account.getId(), user.role(), "ACCOUNT_DELETE", "USER", account.getId(),
                Map.of("platformRole", account.getUserType()));
    }

    private boolean isTrue(Object value) {
        return Boolean.TRUE.equals(value) || (value instanceof Number number && number.intValue() == 1);
    }

    private Long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private Map<String, Object> accountView(UserAccount account) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("userId", account.getId());
        view.put("phone", account.getPhone());
        view.put("email", account.getEmail());
        view.put("nickname", account.getNickname());
        view.put("userType", account.getUserType());
        view.put("status", account.getStatus());
        view.put("createdAt", account.getCreatedAt());
        view.put("lastLoginAt", account.getLastLoginAt());
        return view;
    }

    private Map<String, Object> preferenceView(CandidatePreference preference) {
        Map<String, Object> view = new LinkedHashMap<>();
        if (preference == null) {
            view.put("expectedTitles", List.of());
            view.put("expectedIndustries", List.of());
            view.put("cities", List.of());
            view.put("workModes", List.of());
            view.put("excludeCompanyIds", List.of());
            return view;
        }
        view.put("expectedTitles", preference.getExpectedTitles());
        view.put("expectedIndustries", preference.getExpectedIndustries());
        view.put("cities", preference.getCities());
        view.put("salaryMin", preference.getSalaryMin());
        view.put("salaryMax", preference.getSalaryMax());
        view.put("workModes", preference.getWorkModes());
        view.put("acceptOutsourcing", preference.getAcceptOutsourcing());
        view.put("acceptDispatch", preference.getAcceptDispatch());
        view.put("acceptHeadhunter", preference.getAcceptHeadhunter());
        view.put("excludeCompanyIds", preference.getExcludeCompanyIds());
        return view;
    }

    private List<Map<String, Object>> applicationExport(Long candidateId) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : applicationMapper.listByCandidate(candidateId)) {
            Map<String, Object> item = new LinkedHashMap<>(row);
            Object id = row.get("applicationId");
            if (id instanceof Number number) {
                JobApplication application = applicationMapper.findById(number.longValue());
                if (application != null) {
                    item.put("resumeSnapshot", application.getResumeSnapshot());
                }
            }
            result.add(item);
        }
        return result;
    }

    private List<Map<String, Object>> conversationExport(Long candidateId, Long userId) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> conversation : conversationMapper.listForCandidate(candidateId, userId)) {
            Map<String, Object> item = new LinkedHashMap<>(conversation);
            Object id = conversation.get("conversationId");
            if (id instanceof Number number) {
                List<Map<String, Object>> messages = messageMapper.listByConversation(number.longValue());
                item.put("messages", messages);
            }
            result.add(item);
        }
        return result;
    }
}
