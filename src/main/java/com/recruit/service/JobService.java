/*
 * 文件说明：岗位主服务：创建/编辑/发布/暂停/续期/关闭/删除/复制、权限与审核、岗位成员和维护健康数据。
 * 主要公开能力：createJob、updateJob、deleteJob、publishJob、requestManualReview、jobMembers、updateJobMembers、latestJdCheck、copyJob、listJobs、listJobCards、renewJob、closeJob、health、listApplications、applicationDetail 等。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.common.BizException;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.Company;
import com.recruit.domain.CompanyVerification;
import com.recruit.domain.CompanyVerificationAssessment;
import com.recruit.domain.FileObject;
import com.recruit.domain.Job;
import com.recruit.domain.JobApplication;
import com.recruit.domain.RecruiterProfile;
import com.recruit.dto.Dtos;
import com.recruit.mapper.ApplicationMapper;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.CompanyVerificationAssessmentMapper;
import com.recruit.mapper.CompanyVerificationMapper;
import com.recruit.mapper.JobMapper;
import com.recruit.mapper.ModerationMapper;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import com.recruit.util.CreditCodeUtils;
import com.recruit.util.JobTexts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class JobService {

    private static final Set<String> EMPLOYMENT_TYPES = Set.of("DIRECT", "OUTSOURCING", "DISPATCH", "HEADHUNTER");
    private static final Set<String> WORK_MODES = Set.of("ONSITE", "HYBRID", "REMOTE");
    private static final Set<String> WORK_SITE_TYPES = Set.of("COMPANY_OFFICE", "CLIENT_SITE", "REMOTE", "OTHER");
    private static final Set<String> APPLICATION_STATUSES = Set.of("SCREENING", "INTERVIEW", "OFFER", "HIRED", "REJECTED");
    private static final Set<String> EDUCATION_LEVELS = Set.of(
            "不限", "初中及以下", "高中", "中专/中技", "大专", "本科", "硕士", "博士");

    private final JobMapper jobMapper;
    private final CompanyMapper companyMapper;
    private final ApplicationMapper applicationMapper;
    private final ModerationMapper moderationMapper;
    private final ActivityService activityService;
    private final OutboxService outboxService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final CompanyVerificationMapper companyVerificationMapper;
    private final FileStorageService fileStorageService;
    private final UserMapper userMapper;
    private final NotificationService notificationService;
    private final CompanyVerificationAssessmentMapper assessmentMapper;
    private final JobJdCheckService jobJdCheckService;
    private final JobAccessService jobAccessService;
    private final com.recruit.mapper.JobCollaboratorMapper jobCollaboratorMapper;
    private final com.recruit.mapper.JobFavoriteMapper jobFavoriteMapper;
    private final DictionaryService dictionaryService;
    private final CompanyLicenseOcrService companyLicenseOcrService;
    private final SearchIndexService searchIndexService;

    @Value("${app.verification.auto-approve-enabled:true}")
    private boolean verificationAutoApproveEnabled;
    @Value("${app.verification.risk-threshold:30}")
    private int verificationRiskThreshold;
    @Value("${app.verification.random-sample-rate:0.05}")
    private double verificationSampleRate;

    public JobService(JobMapper jobMapper, CompanyMapper companyMapper, ApplicationMapper applicationMapper,
                      ModerationMapper moderationMapper, ActivityService activityService,
                      OutboxService outboxService, AuditService auditService, ObjectMapper objectMapper,
                      CompanyVerificationMapper companyVerificationMapper,
                      CompanyVerificationAssessmentMapper assessmentMapper,
                      JobJdCheckService jobJdCheckService,
                      JobAccessService jobAccessService,
                      com.recruit.mapper.JobCollaboratorMapper jobCollaboratorMapper,
                      com.recruit.mapper.JobFavoriteMapper jobFavoriteMapper,
                      FileStorageService fileStorageService, UserMapper userMapper,
                      NotificationService notificationService, DictionaryService dictionaryService,
                      CompanyLicenseOcrService companyLicenseOcrService,
                      SearchIndexService searchIndexService) {
        this.jobMapper = jobMapper;
        this.companyMapper = companyMapper;
        this.applicationMapper = applicationMapper;
        this.moderationMapper = moderationMapper;
        this.activityService = activityService;
        this.outboxService = outboxService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.companyVerificationMapper = companyVerificationMapper;
        this.assessmentMapper = assessmentMapper;
        this.jobJdCheckService = jobJdCheckService;
        this.jobAccessService = jobAccessService;
        this.jobCollaboratorMapper = jobCollaboratorMapper;
        this.jobFavoriteMapper = jobFavoriteMapper;
        this.fileStorageService = fileStorageService;
        this.userMapper = userMapper;
        this.notificationService = notificationService;
        this.dictionaryService = dictionaryService;
        this.companyLicenseOcrService = companyLicenseOcrService;
        this.searchIndexService = searchIndexService;
    }

    // 方法说明：createJob：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @Transactional
    public Job createJob(Dtos.JobRequest req, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Company company = requireCompany(recruiter);
        if (req != null && Boolean.TRUE.equals(req.publishNow())) {
            throw BizException.conflict("新岗位需先保存草稿并完成 AI JD 检查后再发布");
        }
        validateJob(req, company);

        Job job = new Job();
        job.setCompanyId(company.getId());
        job.setRecruiterId(recruiter.getId());
        applyJobFields(job, req, company);
        job.setDeclarationStatus("SELF_DECLARED");
        job.setApplications30d(0);
        job.setHandledApplications30d(0);
        job.setInterviews30d(0);
        job.setLifecycleStatus("DRAFT");
        job.setModerationStatus("NORMAL");
        job.setActivityLevel("LOW");
        jobMapper.insertJob(job);
        auditService.log(user.userId(), user.role(), "JOB_DRAFT", "JOB", job.getId(),
                Map.of("title", job.getTitle(), "employmentType", job.getEmploymentType()));
        return job;
    }

    // 方法说明：更新岗位：校验状态、权限和字段后保存。
    @Transactional
    public Job updateJob(Long jobId, Dtos.JobRequest req, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Job job = requireEditableJob(jobId, recruiter);
        Company company = requireCompany(recruiter);
        if (!"DRAFT".equals(job.getLifecycleStatus())) {
            throw BizException.conflict("只有草稿和未通过岗位可以编辑，请复制为草稿后修改");
        }
        boolean wasPublished = !"DRAFT".equals(job.getLifecycleStatus());
        validateJob(req, company);
        applyJobFields(job, req, company);
        jobMapper.updateJob(job);
        if (wasPublished) {
            // Editing a live job takes it offline until the new content passes the JD gate.
            jobMapper.updateLifecycle(jobId, "DRAFT", null);
            outboxService.jobSync(jobId);
            safeDeleteIndex(jobId);
        }
        auditService.log(user.userId(), user.role(), "JOB_EDIT", "JOB", job.getId(),
                Map.of("title", job.getTitle(), "employmentType", job.getEmploymentType()));
        return jobMapper.findJobById(jobId);
    }

    // 方法说明：删除岗位：校验投递关系，清理关联数据与搜索索引。
    @Transactional
    public Map<String, Object> deleteJob(Long jobId, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Job job = requireEditableJob(jobId, recruiter);
        if (applicationMapper.countByJob(jobId) > 0) {
            throw BizException.conflict("该岗位已有投递记录，不能删除，请改为关闭招聘");
        }
        jobFavoriteMapper.deleteByJob(jobId);
        jobCollaboratorMapper.deleteByJob(jobId);
        if (jobMapper.deleteJob(jobId) == 0) {
            throw BizException.conflict("该岗位状态已变化，无法删除");
        }
        outboxService.jobSync(jobId);
        safeDeleteIndex(jobId);
        auditService.log(user.userId(), user.role(), "JOB_DELETE", "JOB", jobId,
                Map.of("title", job.getTitle(), "lifecycleStatus", job.getLifecycleStatus()));
        return Map.of("jobId", jobId, "deleted", true);
    }

    // 方法说明：发布岗位：执行发布状态流转，必要时触发审核与搜索索引。
    @Transactional
    public Map<String, Object> publishJob(Long jobId, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Job job = requireEditableJob(jobId, recruiter);
        if (!"DRAFT".equals(job.getLifecycleStatus()) && !"PAUSED".equals(job.getLifecycleStatus())) {
            throw BizException.conflict("只有草稿或已暂停岗位可以发布");
        }
        Company company = requireCompany(recruiter);
        guardRestricted(company.getId());

        com.recruit.domain.JobJdCheck check = jobJdCheckService.gate(job, company, user.userId());
        Map<String, Object> checkView = jobJdCheckService.view(check);
        LocalDateTime now = LocalDateTime.now();
        boolean checkPassed = "COMPLETED".equals(check.getStatus())
                && (jobJdCheckService.autoPassed(check) || jobJdCheckService.isAdminApproved(check.getId()));
        if (checkPassed) {
            // Already has a completed passing check (for example after manual approval).
            jobMapper.publishJob(jobId, now, now.plusDays(45));
            outboxService.jobSync(jobId);
            safeIndex(jobId);
            auditService.log(user.userId(), user.role(), "JOB_PUBLISH", "JOB", jobId,
                    Map.of("title", job.getTitle(), "employmentType", job.getEmploymentType()));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("jobId", jobId);
            result.put("checkId", check.getId());
            result.put("check", checkView);
            result.put("status", "PUBLISHED");
            result.put("backgroundCheck", false);
            result.put("message", "岗位已发布上线");
            return result;
        }
        // Move to review immediately; the background rule + AI check will decide whether
        // the job becomes PUBLISHED (在招) or is marked review-rejected.
        jobMapper.updateModeration(jobId, "NORMAL");
        jobMapper.updateLifecycle(jobId, "REVIEWING", null);
        outboxService.jobSync(jobId);
        safeDeleteIndex(jobId);
        auditService.log(user.userId(), user.role(), "JOB_SUBMIT_REVIEW", "JOB", jobId,
                Map.of("title", job.getTitle(), "employmentType", job.getEmploymentType()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jobId", jobId);
        result.put("checkId", check.getId());
        result.put("check", checkView);
        result.put("status", "REVIEWING");
        result.put("backgroundCheck", true);
        result.put("message", "岗位已提交审核，规则和 AI JD 校验完成后自动变为在招或未通过");
        return result;
    }

    // 方法说明：requestManualReview：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> requestManualReview(Long jobId, String note, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Job job = requireEditableJob(jobId, recruiter);
        Company company = requireCompany(recruiter);
        com.recruit.domain.JobJdCheck check = jobJdCheckService.latest(job, company);
        if (check == null) {
            throw BizException.conflict("当前岗位还没有审核记录，请先尝试发布");
        }
        if (!"COMPLETED".equals(check.getStatus())) {
            throw BizException.conflict("发布审核尚未完成，请稍后再申请人工复核");
        }
        if (jobJdCheckService.autoPassed(check)) {
            throw BizException.conflict("当前岗位已通过自动审核，无需申请人工复核");
        }
        if (jobJdCheckService.isAdminApproved(check.getId())) {
            throw BizException.conflict("当前岗位已通过人工复核");
        }
        jobJdCheckService.requestManualReview(check, note, user.userId());
        notificationService.notifyAll(userMapper.listAdminUserIds(), "JD_CHECK",
                "岗位发布审核待人工复核",
                company.getName() + " 的岗位「" + job.getTitle() + "」申请人工复核，请到 AI 检查页处理",
                "/admin");
        auditService.log(user.userId(), user.role(), "JD_CHECK_MANUAL_REQUEST", "JOB", job.getId(),
                Map.of("checkId", check.getId(), "note", note == null ? "" : note));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jobId", jobId);
        result.put("checkId", check.getId());
        result.put("status", "MANUAL_REVIEW_REQUESTED");
        result.put("message", "已提交人工复核，平台管理员会尽快处理");
        result.put("check", jobJdCheckService.view(check));
        return result;
    }

    // 方法说明：jobMembers：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> jobMembers(Long jobId, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Job job = jobMapper.findJobById(jobId);
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        jobAccessService.requireAccess(job, recruiter);
        List<Map<String, Object>> team = activeTeamMembers(recruiter.getCompanyId());
        Long ownerRecruiterId = job.getRecruiterId();
        List<Long> collaboratorIds = jobCollaboratorMapper.listRecruiterIdsByJob(jobId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jobId", jobId);
        result.put("ownerRecruiterId", ownerRecruiterId);
        result.put("collaboratorRecruiterIds", collaboratorIds);
        result.put("members", team);
        result.put("canManage", Boolean.TRUE.equals(recruiter.getIsCompanyAdmin()));
        result.put("canEdit", Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())
                || recruiter.getId() != null && recruiter.getId().equals(ownerRecruiterId));
        return result;
    }

    // 方法说明：updateJobMembers：更新、同步或初始化对应数据；保持已有业务约束。
    @Transactional
    public Map<String, Object> updateJobMembers(Long jobId, Dtos.JobMembersRequest req, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        if (!Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())) {
            throw BizException.forbidden("仅企业管理员可以调整岗位负责人和协同人");
        }
        Job job = jobMapper.findJobById(jobId);
        if (job == null || !Objects.equals(job.getCompanyId(), recruiter.getCompanyId())) {
            throw BizException.notFound("岗位不存在");
        }
        if (req == null || req.ownerRecruiterId() == null) {
            throw BizException.badRequest("请选择岗位负责人");
        }
        Map<Long, Map<String, Object>> team = new LinkedHashMap<>();
        for (Map<String, Object> member : activeTeamMembers(recruiter.getCompanyId())) {
            Long id = asLong(member.get("recruiterId"));
            if (id != null) {
                team.put(id, member);
            }
        }
        if (!team.containsKey(req.ownerRecruiterId())) {
            throw BizException.badRequest("岗位负责人必须是本公司在职招聘 HR");
        }
        List<Long> collaboratorIds = req.collaboratorRecruiterIds() == null
                ? List.of() : req.collaboratorRecruiterIds().stream()
                .filter(Objects::nonNull).distinct()
                .filter(id -> !id.equals(req.ownerRecruiterId())).toList();
        if (collaboratorIds.size() > 20) {
            throw BizException.badRequest("协同人最多 20 位");
        }
        for (Long id : collaboratorIds) {
            if (!team.containsKey(id)) {
                throw BizException.badRequest("协同人必须是本公司在职招聘 HR");
            }
        }
        jobMapper.updateRecruiter(jobId, req.ownerRecruiterId());
        jobCollaboratorMapper.deleteByJob(jobId);
        for (Long collaboratorId : collaboratorIds) {
            jobCollaboratorMapper.insertIgnore(jobId, collaboratorId, user.userId());
        }
        auditService.log(user.userId(), user.role(), "JOB_MEMBERS_UPDATE", "JOB", jobId,
                Map.of("ownerRecruiterId", req.ownerRecruiterId(),
                        "collaboratorCount", collaboratorIds.size()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jobId", jobId);
        result.put("ownerRecruiterId", req.ownerRecruiterId());
        result.put("collaboratorRecruiterIds", collaboratorIds);
        return result;
    }

    private List<Map<String, Object>> activeTeamMembers(Long companyId) {
        return companyMapper.listTeamMembers(companyId).stream()
                .filter(member -> "ACTIVE".equals(String.valueOf(member.get("status"))))
                .toList();
    }

    // 方法说明：latestJdCheck：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> latestJdCheck(Long jobId, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Job job = requireEditableJob(jobId, recruiter);
        Company company = requireCompany(recruiter);
        return jobJdCheckService.view(jobJdCheckService.latest(job, company));
    }

    // 方法说明：copyJob：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Job copyJob(Long jobId, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Job source = requireEditableJob(jobId, recruiter);
        Company company = requireCompany(recruiter);
        Job copy = new Job();
        copy.setCompanyId(source.getCompanyId());
        copy.setRecruiterId(recruiter.getId());
        copy.setTitle(source.getTitle());
        copy.setPositionName(source.getPositionName());
        copy.setDescription(source.getDescription());
        copy.setResponsibilities(source.getResponsibilities());
        copy.setRequirements(source.getRequirements());
        copy.setSkills(source.getSkills());
        copy.setIndustry(source.getIndustry());
        copy.setCity(source.getCity());
        copy.setDistrict(source.getDistrict());
        copy.setAddress(source.getAddress());
        copy.setWorkMode(source.getWorkMode());
        copy.setEmploymentType(source.getEmploymentType());
        copy.setDeclarationStatus(source.getDeclarationStatus());
        copy.setContractSigner(source.getContractSigner());
        copy.setClientName(source.getClientName());
        copy.setWorkSiteType(source.getWorkSiteType());
        copy.setSalaryMin(source.getSalaryMin());
        copy.setSalaryMax(source.getSalaryMax());
        copy.setSalaryMonths(source.getSalaryMonths());
        copy.setHeadcount(source.getHeadcount());
        copy.setEducation(source.getEducation());
        copy.setExperienceMin(source.getExperienceMin());
        copy.setExperienceMax(source.getExperienceMax());
        copy.setBenefits(source.getBenefits());
        copy.setLifecycleStatus("DRAFT");
        copy.setModerationStatus("NORMAL");
        copy.setActivityLevel("LOW");
        copy.setApplications30d(0);
        copy.setHandledApplications30d(0);
        copy.setInterviews30d(0);
        copy.setSearchText(JobTexts.buildSearchText(copy.getTitle(), copy.getPositionName(), copy.getDescription(),
                copy.getRequirements(), copy.getSkills(), copy.getCity(), copy.getIndustry(), company.getName()));
        jobMapper.insertJob(copy);
        auditService.log(user.userId(), user.role(), "JOB_COPY", "JOB", copy.getId(),
                Map.of("sourceJobId", jobId, "title", copy.getTitle()));
        return copy;
    }

    private void applyJobFields(Job job, Dtos.JobRequest req, Company company) {
        job.setTitle(req.title().trim());
        job.setPositionName(dictionaryService.requireJobPosition(req.positionName()));
        job.setDescription(req.description());
        job.setResponsibilities(req.responsibilities());
        job.setRequirements(req.requirements());
        job.setSkills(toJson(req.skills()));
        job.setIndustry(dictionaryService.requireIndustry(req.industry()));
        job.setCity(req.city().trim());
        job.setDistrict(req.district());
        job.setAddress(req.address());
        job.setWorkMode(req.workMode() == null || req.workMode().isBlank() ? "ONSITE" : req.workMode().trim().toUpperCase());
        job.setEmploymentType(req.employmentType().trim().toUpperCase());
        job.setContractSigner(req.contractSigner().trim());
        job.setClientName(req.clientName());
        job.setWorkSiteType(req.workSiteType().trim().toUpperCase());
        job.setSalaryMin(req.salaryMin());
        job.setSalaryMax(req.salaryMax());
        job.setSalaryMonths(req.salaryMonths() == null ? 12 : Math.max(req.salaryMonths(), 1));
        job.setHeadcount(req.headcount() == null ? 1 : Math.max(req.headcount(), 1));
        job.setEducation(req.education());
        job.setExperienceMin(req.experienceMin());
        job.setExperienceMax(req.experienceMax());
        job.setBenefits(toJson(req.benefits()));
        job.setSearchText(JobTexts.buildSearchText(job.getTitle(), job.getPositionName(), job.getDescription(),
                job.getRequirements(), job.getSkills(), job.getCity(), job.getIndustry(), company.getName()));
    }

    private void initializePublished(Job job, LocalDateTime now) {
        job.setLifecycleStatus("PUBLISHED");
        job.setModerationStatus("NORMAL");
        job.setActivityLevel("ACTIVE");
        job.setLastEffectiveActionAt(now);
        job.setLastRenewedAt(now);
        job.setExpiresAt(now.plusDays(45));
        job.setPublishedAt(now);
    }

    private Company requireCompany(RecruiterProfile recruiter) {
        Company company = companyMapper.findCompanyById(recruiter.getCompanyId());
        if (company == null) {
            throw BizException.forbidden("招聘者未绑定企业");
        }
        return company;
    }

    private void validateJob(Dtos.JobRequest req, Company company) {
        if (req == null) {
            throw BizException.badRequest("请求内容为空");
        }
        if (req.positionName() == null || req.positionName().isBlank()) {
            throw BizException.badRequest("请选择标准岗位");
        }
        dictionaryService.requireJobPosition(req.positionName());
        if (req.title() == null || req.title().isBlank()) {
            throw BizException.badRequest("岗位名称不能为空");
        }
        String customTitle = req.title().trim();
        if (customTitle.length() < 2 || customTitle.length() > 60) {
            throw BizException.badRequest("岗位名称长度需为 2-60 个字符");
        }
        if (customTitle.contains("\n") || customTitle.contains("\r")
                || customTitle.chars().anyMatch(Character::isISOControl)) {
            throw BizException.badRequest("岗位名称不能包含换行或控制字符");
        }
        if (req.industry() == null || req.industry().isBlank()) {
            throw BizException.badRequest("请选择岗位所属行业");
        }
        dictionaryService.requireIndustry(req.industry());
        if (req.city() == null || req.city().isBlank()) {
            throw BizException.badRequest("工作城市不能为空");
        }
        if (req.city().trim().length() > 64) {
            throw BizException.badRequest("工作城市最多 64 个字符");
        }
        if (req.description() == null || req.description().isBlank()) {
            throw BizException.badRequest("岗位描述不能为空");
        }
        if (req.description().length() > 5000) {
            throw BizException.badRequest("岗位描述最多 5000 个字符");
        }
        if (req.responsibilities() != null && req.responsibilities().length() > 5000) {
            throw BizException.badRequest("工作职责最多 5000 个字符");
        }
        if (req.requirements() == null || req.requirements().isBlank()) {
            throw BizException.badRequest("任职要求不能为空");
        }
        if (req.requirements().length() > 3000) {
            throw BizException.badRequest("任职要求最多 3000 个字符");
        }
        if (req.contractSigner() != null && req.contractSigner().trim().length() > 255
                || (req.clientName() != null && req.clientName().trim().length() > 255)) {
            throw BizException.badRequest("签约主体或客户名称最多 255 个字符");
        }
        if (req.district() != null && req.district().trim().length() > 64) {
            throw BizException.badRequest("区县最多 64 个字符");
        }
        if (req.address() != null && req.address().trim().length() > 255) {
            throw BizException.badRequest("详细地址最多 255 个字符");
        }
        if (req.skills() != null) {
            if (req.skills().size() > 30) {
                throw BizException.badRequest("技能标签最多 30 个");
            }
            for (String skill : req.skills()) {
                if (skill != null && skill.trim().length() > 30) {
                    throw BizException.badRequest("单个技能标签最多 30 个字符");
                }
            }
        }
        if (req.benefits() != null) {
            if (req.benefits().size() > 30) {
                throw BizException.badRequest("福利标签最多 30 个");
            }
            for (String benefit : req.benefits()) {
                if (benefit != null && benefit.trim().length() > 30) {
                    throw BizException.badRequest("单个福利标签最多 30 个字符");
                }
            }
        }
        if (req.salaryMin() == null || req.salaryMax() == null) {
            throw BizException.badRequest("薪资范围不能为空");
        }
        if (req.salaryMin() < 0 || req.salaryMax() < req.salaryMin() || req.salaryMax() > 1_000_000) {
            throw BizException.badRequest("薪资范围不合法，需在 0-1000000 元/月之间");
        }
        if (req.salaryMonths() != null && (req.salaryMonths() < 1 || req.salaryMonths() > 24)) {
            throw BizException.badRequest("薪资月数需在 1-24 个月之间");
        }
        if (req.headcount() != null && (req.headcount() < 1 || req.headcount() > 1000)) {
            throw BizException.badRequest("招聘人数需在 1-1000 人之间");
        }
        if (req.experienceMin() != null && req.experienceMin() < 0
                || req.experienceMax() != null && (req.experienceMax() < 0 || req.experienceMax() > 60)
                || (req.experienceMin() != null && req.experienceMax() != null
                && req.experienceMin() > req.experienceMax())) {
            throw BizException.badRequest("经验年限不合法，需在 0-60 年之间且下限不大于上限");
        }
        if (req.employmentType() == null || req.employmentType().isBlank()) {
            throw BizException.badRequest("请选择用工形式");
        }
        String type = req.employmentType().trim().toUpperCase();
        if (!EMPLOYMENT_TYPES.contains(type)) {
            throw BizException.badRequest("不支持的用工形式");
        }
        if (req.contractSigner() == null || req.contractSigner().isBlank()) {
            throw BizException.badRequest("劳动合同签约主体不能为空");
        }
        if (req.education() != null && !req.education().isBlank()
                && !EDUCATION_LEVELS.contains(req.education().trim())) {
            throw BizException.badRequest("请选择系统内置的学历要求");
        }
        if (req.workSiteType() == null || req.workSiteType().isBlank()) {
            throw BizException.badRequest("请选择实际工作地点类型");
        }
        if (!WORK_SITE_TYPES.contains(req.workSiteType().trim().toUpperCase())) {
            throw BizException.badRequest("不支持的工作地点类型");
        }
        if (req.workMode() != null && !req.workMode().isBlank()
                && !WORK_MODES.contains(req.workMode().trim().toUpperCase())) {
            throw BizException.badRequest("不支持的工作方式");
        }
        if ("DIRECT".equals(type)
                && !req.contractSigner().trim().equalsIgnoreCase(company.getName())
                && !Boolean.TRUE.equals(req.confirmDirect())) {
            throw new BizException(409, 40902, "声明直招但签约主体不是发布企业，请确认是否为关联主体");
        }
    }

    // 方法说明：listJobs：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public List<Job> listJobs(AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        return visibleJobCards(recruiter).stream()
                .map(m -> jobMapper.findJobById(((Number) m.get("jobId")).longValue()))
                .filter(Objects::nonNull)
                .toList();
    }

    // 方法说明：listJobCards：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public Map<String, Object> listJobCards(AuthUser user, String scope) {
        return listJobCards(user, scope, null, null, null, null, null, null);
    }

    // 方法说明：listJobCards：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public Map<String, Object> listJobCards(AuthUser user, String scope, String keyword, String status,
                                            String city, String employmentType, Integer page, Integer size) {
        RecruiterProfile recruiter = requireRecruiter(user);
        List<Map<String, Object>> cards = jobCardsForScope(recruiter, scope);
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        String normalizedStatus = status == null ? "" : status.trim().toUpperCase();
        String normalizedCity = city == null ? "" : city.trim();
        String normalizedEmployment = employmentType == null ? "" : employmentType.trim().toUpperCase();
        List<Map<String, Object>> filtered = cards.stream().filter(card -> {
            String lifecycle = String.valueOf(card.get("lifecycleStatus"));
            String moderation = String.valueOf(card.get("moderationStatus"));
            if ("REJECTED".equals(normalizedStatus)) {
                if (!"DRAFT".equals(lifecycle) || !"REJECTED".equals(moderation)) {
                    return false;
                }
            } else if ("DRAFT".equals(normalizedStatus)) {
                if (!"DRAFT".equals(lifecycle) || "REJECTED".equals(moderation)) {
                    return false;
                }
            } else if (!normalizedStatus.isEmpty() && !normalizedStatus.equals(lifecycle)) {
                return false;
            }
            if (!normalizedCity.isEmpty() && !normalizedCity.equals(String.valueOf(card.get("city")))) {
                return false;
            }
            if (!normalizedEmployment.isEmpty()
                    && !normalizedEmployment.equalsIgnoreCase(String.valueOf(card.get("employmentType")))) {
                return false;
            }
            if (!kw.isEmpty()) {
                String haystack = (String.valueOf(card.get("title")) + " "
                        + String.valueOf(card.get("city")) + " "
                        + String.valueOf(card.get("district")) + " "
                        + String.valueOf(card.get("industry")) + " "
                        + String.valueOf(card.get("skills"))).toLowerCase();
                if (!haystack.contains(kw)) {
                    return false;
                }
            }
            return true;
        }).toList();

        boolean paged = page != null || size != null;
        int currentPage = page == null ? 1 : Math.max(1, page);
        int pageSize = size == null ? 15 : Math.min(Math.max(1, size), 100);
        int total = filtered.size();
        List<Map<String, Object>> items;
        if (paged) {
            int from = Math.min((currentPage - 1) * pageSize, total);
            int to = Math.min(from + pageSize, total);
            items = new ArrayList<>(filtered.subList(from, to));
        } else {
            items = new ArrayList<>(filtered);
        }

        java.util.Set<Long> pipelineJobIds = jobAccessService.visibleJobIds(recruiter);
        for (Map<String, Object> card : items) {
            Long jobId = asLong(card.get("jobId"));
            boolean admin = Boolean.TRUE.equals(recruiter.getIsCompanyAdmin());
            boolean owner = recruiter.getId() != null && recruiter.getId().equals(asLong(card.get("recruiterId")));
            card.put("canEdit", admin || owner);
            card.put("canManagePipeline", admin || owner || (jobId != null && pipelineJobIds.contains(jobId)));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", total);
        result.put("page", currentPage);
        result.put("size", paged ? pageSize : total);
        result.put("hasMore", paged && (long) currentPage * pageSize < total);
        return result;
    }

    private List<Map<String, Object>> visibleJobCards(RecruiterProfile recruiter) {
        return jobMapper.listCardsByCompany(recruiter.getCompanyId());
    }

    /**
     * Company admins default to all company jobs; HR defaults to jobs they own
     * or collaborate on. Both roles can explicitly ask for all/mine.
     */
    private List<Map<String, Object>> jobCardsForScope(RecruiterProfile recruiter, String scope) {
        List<Map<String, Object>> cards = visibleJobCards(recruiter);
        boolean admin = Boolean.TRUE.equals(recruiter.getIsCompanyAdmin());
        boolean mine;
        if ("mine".equalsIgnoreCase(scope)) {
            mine = true;
        } else if ("all".equalsIgnoreCase(scope)) {
            mine = false;
        } else {
            mine = !admin;
        }
        if (!mine) {
            return cards;
        }
        if (admin) {
            return cards.stream()
                    .filter(card -> recruiter.getId() != null
                            && recruiter.getId().equals(asLong(card.get("recruiterId"))))
                    .toList();
        }
        java.util.Set<Long> visibleIds = jobAccessService.visibleJobIds(recruiter);
        return cards.stream()
                .filter(card -> visibleIds.contains(asLong(card.get("jobId"))))
                .toList();
    }

    private Long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value != null) {
            try {
                return Long.parseLong(value.toString());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    // 方法说明：renewJob：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> renewJob(Long jobId, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Job job = requireEditableJob(jobId, recruiter);
        guardRestricted(companyIdOf(job));
        if ("EXPIRED".equals(job.getLifecycleStatus()) || "CLOSED".equals(job.getLifecycleStatus())) {
            throw BizException.conflict("已关闭或过期的岗位不能续期，请重新发布");
        }
        if ("DRAFT".equals(job.getLifecycleStatus())) {
            throw BizException.conflict("草稿岗位请先发布，再进行续期");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expires = now.plusDays(45);
        jobMapper.updateRenewal(jobId, now, expires);
        outboxService.jobSync(jobId);
        auditService.log(user.userId(), user.role(), "JOB_RENEW", "JOB", jobId, Map.of("expiresAt", expires));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jobId", jobId);
        result.put("lastRenewedAt", now);
        result.put("expiresAt", expires);
        return result;
    }

    // 方法说明：closeJob：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> closeJob(Long jobId, AuthUser user, Dtos.CloseJobRequest request) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Job job = requireEditableJob(jobId, recruiter);
        if ("DRAFT".equals(job.getLifecycleStatus())) {
            throw BizException.conflict("草稿岗位不能暂停或关闭，请先发布");
        }
        String reason = request == null || request.reason() == null ? "CLOSED" : request.reason().trim().toUpperCase();
        String status = "PAUSED".equals(reason) ? "PAUSED" : "CLOSED";
        LocalDateTime closedAt = "PAUSED".equals(status) ? null : LocalDateTime.now();
        jobMapper.updateLifecycle(jobId, status, closedAt);
        outboxService.jobSync(jobId);
        auditService.log(user.userId(), user.role(), "JOB_CLOSE", "JOB", jobId,
                Map.of("status", status, "reason", reason));
        return Map.of("jobId", jobId, "lifecycleStatus", status);
    }

    // 方法说明：health：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> health(Long jobId, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Job job = requireOwnedJob(jobId, recruiter);
        Company company = companyMapper.findCompanyById(job.getCompanyId());
        Map<String, Object> stats = applicationMapper.statsByJob(jobId, LocalDateTime.now().minusDays(30));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("job", job);
        result.put("company", company);
        result.put("stats", stats);
        result.put("activePenalties", moderationMapper.countActivePenaltyByCompany(job.getCompanyId(), LocalDateTime.now()));
        result.put("penalties", moderationMapper.listPenaltiesByCompany(job.getCompanyId()));
        return result;
    }

    // 方法说明：listApplications：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public List<Map<String, Object>> listApplications(AuthUser user, Long jobId) {
        RecruiterProfile recruiter = requireRecruiter(user);
        if (jobId != null) {
            Job job = jobMapper.findJobById(jobId);
            if (job == null) {
                throw BizException.notFound("岗位不存在");
            }
            jobAccessService.requireAccess(job, recruiter);
            return applicationMapper.listByCompany(recruiter.getCompanyId(), jobId);
        }
        List<Map<String, Object>> applications = applicationMapper.listByCompany(recruiter.getCompanyId(), null);
        if (Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())) {
            return applications;
        }
        java.util.Set<Long> visibleJobIds = jobAccessService.visibleJobIds(recruiter);
        return applications.stream()
                .filter(application -> visibleJobIds.contains(asLong(application.get("jobId"))))
                .toList();
    }

    // 方法说明：applicationDetail：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> applicationDetail(Long applicationId, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        JobApplication application = applicationMapper.findById(applicationId);
        if (application == null) {
            throw BizException.notFound("投递不存在");
        }
        Job job = jobMapper.findJobById(application.getJobId());
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        jobAccessService.requireAccess(job, recruiter);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("applicationId", application.getId());
        result.put("jobId", job.getId());
        result.put("jobTitle", job.getTitle());
        result.put("candidateId", application.getCandidateId());
        result.put("status", application.getStatus());
        result.put("createdAt", application.getCreatedAt());
        try {
            result.put("resume", application.getResumeSnapshot() == null
                    ? Map.of() : objectMapper.readValue(application.getResumeSnapshot(),
                    new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
                    }));
        } catch (Exception e) {
            result.put("resume", Map.of());
        }
        return result;
    }

    // 方法说明：招聘者流转投递状态：校验当前状态、权限并通知候选人。
    @Transactional
    public Map<String, Object> transitionApplication(Long applicationId, Dtos.TransitionRequest req, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        JobApplication application = applicationMapper.findById(applicationId);
        if (application == null) {
            throw BizException.notFound("投递不存在");
        }
        Job job = jobMapper.findJobById(application.getJobId());
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        jobAccessService.requireAccess(job, recruiter);
        guardRestricted(recruiter.getCompanyId());
        if (req == null || req.status() == null) {
            throw BizException.badRequest("缺少状态");
        }
        String status = req.status().trim().toUpperCase();
        if (!APPLICATION_STATUSES.contains(status)) {
            throw BizException.badRequest("不支持的投递状态");
        }
        if ("WITHDRAWN".equals(application.getStatus())) {
            throw BizException.conflict("候选人已撤回投递");
        }
        LocalDateTime now = LocalDateTime.now();
        applicationMapper.updateStatus(applicationId, status, now, now);
        activityService.effectiveAction(job.getId());
        companyMapper.updateRecruiterEffective(recruiter.getId(), now);
        auditService.log(user.userId(), user.role(), "APPLICATION_TRANSITION", "APPLICATION", applicationId,
                Map.of("status", status, "jobId", job.getId()));
        CandidateProfile candidate = userMapper.findCandidateById(application.getCandidateId());
        if (candidate != null && !"INTERVIEW".equals(status)) {
            notificationService.notify(candidate.getUserId(), "APPLICATION", "投递状态更新",
                    "「" + job.getTitle() + "」的投递状态变为：" + applicationStatusLabel(status),
                    "/applications");
        }
        return Map.of("applicationId", applicationId, "status", status);
    }

    // 方法说明：companyInfo：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> companyInfo(AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Company company = companyMapper.findCompanyById(recruiter.getCompanyId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("recruiter", recruiter);
        result.put("company", company);
        result.put("activePenalties", moderationMapper.countActivePenaltyByCompany(company.getId(), LocalDateTime.now()));
        CompanyVerification latest = companyVerificationMapper.findLatestByCompany(company.getId());
        result.put("verification", latest);
        result.put("assessment", latest == null ? null : assessmentMapper.findByVerificationId(latest.getId()));
        return result;
    }

    // 方法说明：updateCompanyProfile：更新、同步或初始化对应数据；保持已有业务约束。
    @Transactional
    public Company updateCompanyProfile(Dtos.CompanyProfileRequest req, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        requireCompanyAdmin(recruiter);
        Company company = companyMapper.findCompanyById(recruiter.getCompanyId());
        if (company == null) {
            throw BizException.forbidden("招聘者未绑定企业");
        }
        if (req == null) {
            throw BizException.badRequest("请求内容为空");
        }
        String name = req.name() == null || req.name().isBlank() ? company.getName() : req.name().trim();
        if (name.length() > 200 || name.chars().anyMatch(Character::isISOControl)) {
            throw BizException.badRequest("公司名称最多 200 个字符且不能包含控制字符");
        }
        if (req.address() != null && req.address().trim().length() > 255) {
            throw BizException.badRequest("公司地址最多 255 个字符");
        }
        if (req.website() != null && req.website().trim().length() > 255) {
            throw BizException.badRequest("公司网站最多 255 个字符");
        }
        if (req.description() != null && req.description().length() > 2000) {
            throw BizException.badRequest("公司简介最多 2000 个字符");
        }
        String creditCode = req.unifiedSocialCreditCode() == null ? company.getUnifiedSocialCreditCode()
                : (req.unifiedSocialCreditCode().isBlank() ? null : req.unifiedSocialCreditCode().trim().toUpperCase());
        String companyType = req.companyType() == null || req.companyType().isBlank()
                ? company.getCompanyType() : req.companyType().trim().toUpperCase();
        if (!Set.of("GENERAL", "HR_SERVICE").contains(companyType)) {
            throw BizException.badRequest("不支持的企业类型");
        }
        boolean nameChanged = !Objects.equals(name, company.getName());
        boolean codeChanged = !Objects.equals(creditCode, company.getUnifiedSocialCreditCode());
        boolean identityChanged = nameChanged || codeChanged;
        String previousType = company.getCompanyType();
        List<String> rawIndustries = req.industries() != null
                ? req.industries()
                : (req.industry() == null || req.industry().isBlank() ? List.of() : List.of(req.industry()));
        List<String> industries = dictionaryService.requireIndustries(rawIndustries);
        company.setName(name);
        company.setUnifiedSocialCreditCode(creditCode);
        company.setCompanyType(companyType);
        company.setIndustries(industries.isEmpty() ? null : String.join(",", industries));
        company.setIndustry(industries.isEmpty() ? null : industries.get(0));
        company.setSize(req.size());
        company.setCity(req.city());
        company.setAddress(req.address());
        company.setWebsite(req.website());
        company.setLogoUrl(req.logoUrl());
        company.setDescription(req.description());
        try {
            companyMapper.updateProfile(company);
        } catch (DuplicateKeyException e) {
            throw BizException.conflict("统一社会信用代码已被其他企业使用");
        }
        if (identityChanged) {
            LocalDateTime now = LocalDateTime.now();
            CompanyVerification latest = companyVerificationMapper.findLatestByCompany(company.getId());
            if (latest != null && "PENDING".equals(latest.getStatus())) {
                companyVerificationMapper.updateReview(latest.getId(), "REJECTED", null,
                        "企业主体信息已变更，需重新提交认证", now);
            }
            companyMapper.updateVerification(company.getId(), "UNVERIFIED", null);
        }
        if (!Objects.equals(previousType, companyType) || nameChanged || codeChanged) {
            for (Long jobId : jobMapper.listJobIdsByCompany(company.getId())) {
                outboxService.jobSync(jobId);
            }
        }
        auditService.log(user.userId(), user.role(), "COMPANY_PROFILE_UPDATE", "COMPANY", company.getId(),
                Map.of("companyType", companyType, "identityChanged", identityChanged));
        return companyMapper.findCompanyById(company.getId());
    }

    // 方法说明：submitCompanyVerification：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> submitCompanyVerification(Dtos.CompanyVerificationRequest req, AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        requireCompanyAdmin(recruiter);
        Company company = companyMapper.findCompanyById(recruiter.getCompanyId());
        if (company == null) {
            throw BizException.forbidden("招聘者未绑定企业");
        }
        if ("VERIFIED".equals(company.getVerifiedStatus())) {
            throw BizException.conflict("企业已经通过认证");
        }
        CompanyVerification latest = companyVerificationMapper.findLatestByCompany(company.getId());
        if ("PENDING".equals(company.getVerifiedStatus())
                || (latest != null && "PENDING".equals(latest.getStatus()))) {
            throw BizException.conflict("认证材料正在审核中，请耐心等待");
        }
        if (req == null || req.businessLicenseFileId() == null) {
            throw BizException.badRequest("请上传营业执照");
        }
        if (req.note() != null && req.note().length() > 500) {
            throw BizException.badRequest("认证说明不能超过 500 字");
        }
        String creditCode = company.getUnifiedSocialCreditCode();
        if (creditCode == null || creditCode.isBlank()) {
            throw BizException.badRequest("请先在“企业资料”中填写统一社会信用代码");
        }
        creditCode = creditCode.trim().toUpperCase();
        if (!CreditCodeUtils.isValid(creditCode)) {
            throw BizException.badRequest("统一社会信用代码格式或校验位不正确");
        }
        if (company.getName() == null || company.getName().isBlank()) {
            throw BizException.badRequest("请先填写企业名称");
        }
        FileObject license = fileStorageService.findOwnedOrThrow(req.businessLicenseFileId(), user);
        FileObject authorization = req.authorizationFileId() == null ? null
                : fileStorageService.findOwnedOrThrow(req.authorizationFileId(), user);

        // OCR the uploaded license at submission time, not only in the helper UI.
        // This prevents a rejected/failed license sample from being auto-approved by
        // relying on a manually entered valid credit code.
        Map<String, Object> ocr = companyLicenseOcrService.ocr(license.getId(), user);
        String ocrCode = String.valueOf(ocr.getOrDefault("unifiedSocialCreditCode", "")).trim().toUpperCase();
        String ocrName = String.valueOf(ocr.getOrDefault("companyName", "")).trim();
        if (ocrCode.isBlank() || !CreditCodeUtils.isValid(ocrCode)) {
            throw BizException.badRequest("营业执照识别出的统一社会信用代码缺失或校验位不正确");
        }
        if (!ocrCode.equals(creditCode)) {
            throw BizException.badRequest("营业执照识别出的统一社会信用代码与企业资料不一致");
        }
        if (ocrName.isBlank() || !normalizeCompanyName(ocrName).equals(normalizeCompanyName(company.getName()))) {
            throw BizException.badRequest("营业执照识别出的企业名称与企业资料不一致");
        }
        LocalDate licenseValidTo = parseLicenseDate(String.valueOf(ocr.getOrDefault("validTo", "")));
        if (licenseValidTo != null && licenseValidTo.isBefore(LocalDate.now())) {
            throw BizException.badRequest("营业执照已过营业期限");
        }

        LocalDateTime now = LocalDateTime.now();

        CompanyVerification verification = new CompanyVerification();
        verification.setCompanyId(company.getId());
        verification.setSubmittedByUserId(user.userId());
        verification.setBusinessLicenseFileId(license.getId());
        verification.setBusinessLicenseName(license.getOriginalName());
        verification.setAuthorizationFileId(authorization == null ? null : authorization.getId());
        verification.setAuthorizationName(authorization == null ? null : authorization.getOriginalName());
        verification.setNote(req.note());
        verification.setStatus("PENDING");
        companyVerificationMapper.insertVerification(verification);

        VerificationRisk risk = assessVerification(company, license, authorization, now);
        CompanyVerificationAssessment assessment = new CompanyVerificationAssessment();
        assessment.setVerificationId(verification.getId());
        assessment.setCompanyId(company.getId());
        assessment.setProvider("RULE");
        assessment.setCreditCode(creditCode);
        assessment.setRiskScore(risk.score());
        assessment.setDecision(risk.autoApproved() ? "AUTO_APPROVED" : "MANUAL_REVIEW");
        assessment.setSampled(risk.sampled());
        assessment.setReasons(toJson(risk.reasons()));
        assessmentMapper.insertAssessment(assessment);

        if (risk.autoApproved()) {
            String note = "基础自动核验通过（风险分 " + risk.score() + "）";
            companyVerificationMapper.updateReview(verification.getId(), "APPROVED", null, note, now);
            companyMapper.updateVerification(company.getId(), "VERIFIED", now);
            verification.setStatus("APPROVED");
            verification.setReviewNote(note);
            verification.setReviewedAt(now);
            auditService.log(user.userId(), user.role(), "COMPANY_VERIFICATION_AUTO_APPROVE", "COMPANY",
                    company.getId(), Map.of("verificationId", verification.getId(), "riskScore", risk.score()));
            notificationService.notifyAll(companyMapper.listRecruiterUserIdsByCompany(company.getId()),
                    "VERIFICATION", "企业认证通过", "企业已通过基础自动核验，可以发布岗位", "/recruiter/company");
        } else {
            companyMapper.updateVerification(company.getId(), "PENDING", null);
            auditService.log(user.userId(), user.role(), "COMPANY_VERIFICATION_SUBMIT", "COMPANY", company.getId(),
                    Map.of("verificationId", verification.getId(), "riskScore", risk.score()));
            notificationService.notifyAll(userMapper.listAdminUserIds(), "VERIFICATION", "新的企业认证申请",
                    company.getName() + " 提交了认证材料，需要人工审核", "/admin");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("verificationId", verification.getId());
        result.put("status", verification.getStatus());
        result.put("autoApproved", risk.autoApproved());
        result.put("riskScore", risk.score());
        result.put("riskReasons", risk.reasons());
        return result;
    }

    private VerificationRisk assessVerification(Company company, FileObject license,
                                                 FileObject authorization, LocalDateTime now) {
        int risk = 10;
        List<String> reasons = new ArrayList<>();
        if ("HR_SERVICE".equals(company.getCompanyType())) {
            risk += 40;
            reasons.add("人力资源服务机构需要人工核验");
        }
        if (authorization == null) {
            risk += 40;
            reasons.add("未提供授权材料，需要补充或人工审核");
        }
        String fileType = license.getFileType() == null ? "" : license.getFileType().toUpperCase();
        if (!"IMAGE".equals(fileType) && !"DOCUMENT".equals(fileType)) {
            risk += 20;
            reasons.add("营业执照不是图片或文档格式");
        }
        if (license.getSizeBytes() != null && license.getSizeBytes() < 20 * 1024) {
            risk += 10;
            reasons.add("营业执照文件较小，可能不够清晰");
        }
        long violations = moderationMapper.countConfirmedViolationsSince(company.getId(), now.minusDays(90));
        if (violations > 0) {
            risk += 30;
            reasons.add("近 90 天存在已确认违规");
        }
        risk = Math.min(100, risk);
        boolean sampled = false;
        boolean auto = false;
        if (verificationAutoApproveEnabled && risk <= verificationRiskThreshold) {
            sampled = ThreadLocalRandom.current().nextDouble() < verificationSampleRate;
            if (sampled) {
                reasons.add("随机抽检进入人工队列");
            } else {
                auto = true;
            }
        }
        return new VerificationRisk(risk, auto, sampled, reasons);
    }

    // 方法说明：supplementCompanyAuthorization：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> supplementCompanyAuthorization(Dtos.CompanyVerificationSupplementRequest req,
                                                                AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        requireCompanyAdmin(recruiter);
        Company company = companyMapper.findCompanyById(recruiter.getCompanyId());
        if (company == null) {
            throw BizException.forbidden("招聘者未绑定企业");
        }
        CompanyVerification verification = companyVerificationMapper.findLatestByCompany(company.getId());
        if (verification == null || !"PENDING".equals(verification.getStatus())
                || !"PENDING".equals(company.getVerifiedStatus())) {
            throw BizException.conflict("当前没有待审核的企业认证，无法补交授权材料");
        }
        if (req == null || req.authorizationFileId() == null) {
            throw BizException.badRequest("请上传授权材料");
        }
        FileObject authorization = fileStorageService.findOwnedOrThrow(req.authorizationFileId(), user);
        companyVerificationMapper.updateAuthorization(verification.getId(), authorization.getId(),
                authorization.getOriginalName(), req.note());
        auditService.log(user.userId(), user.role(), "COMPANY_VERIFICATION_AUTH_SUPPLEMENT", "COMPANY",
                company.getId(), Map.of("verificationId", verification.getId(),
                        "authorizationFileId", authorization.getId()));
        notificationService.notifyAll(userMapper.listAdminUserIds(), "VERIFICATION", "企业认证补充授权材料",
                company.getName() + " 已补充授权材料，请继续审核", "/admin");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("verificationId", verification.getId());
        result.put("authorizationFileId", authorization.getId());
        result.put("authorizationName", authorization.getOriginalName());
        result.put("message", "授权材料已补交");
        return result;
    }

    private String normalizeCompanyName(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[\\s（）()·,，、.。;；:：-]", "").toUpperCase();
    }

    private LocalDate parseLicenseDate(String value) {
        if (value == null || value.isBlank() || value.contains("长期")) {
            return null;
        }
        Matcher matcher = Pattern.compile("(\\d{4})\\D?(\\d{1,2})\\D?(\\d{1,2})").matcher(value);
        if (!matcher.find()) {
            return null;
        }
        try {
            return LocalDate.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                    Integer.parseInt(matcher.group(3)));
        } catch (Exception e) {
            return null;
        }
    }

    private void safeIndex(Long jobId) {
        try {
            searchIndexService.indexJob(jobId);
        } catch (Exception e) {
            log.warn("Direct search index update failed for job {}: {}", jobId, e.getMessage());
        }
    }

    private void safeDeleteIndex(Long jobId) {
        try {
            searchIndexService.deleteJob(jobId);
        } catch (Exception e) {
            log.warn("Direct search index delete failed for job {}: {}", jobId, e.getMessage());
        }
    }

    private void requireCompanyAdmin(RecruiterProfile recruiter) {
        if (!Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())) {
            throw BizException.forbidden("仅企业管理员可操作");
        }
    }

    private record VerificationRisk(int score, boolean autoApproved, boolean sampled, List<String> reasons) {
    }

    private String applicationStatusLabel(String status) {
        return switch (status) {
            case "SCREENING" -> "筛选中";
            case "INTERVIEW" -> "面试中";
            case "OFFER" -> "已发 Offer";
            case "HIRED" -> "已录用";
            case "REJECTED" -> "不合适";
            default -> status;
        };
    }

    // 方法说明：penalties：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> penalties(AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        return Map.of("items", moderationMapper.listPenaltiesByCompany(recruiter.getCompanyId()));
    }

    // 方法说明：dashboard：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> dashboard(AuthUser user, String scope) {
        RecruiterProfile recruiter = requireRecruiter(user);
        List<Map<String, Object>> cards = jobCardsForScope(recruiter, scope);
        long active = cards.stream().filter(c -> "ACTIVE".equals(String.valueOf(c.get("activityLevel")))).count();
        long draft = cards.stream().filter(c -> "DRAFT".equals(String.valueOf(c.get("lifecycleStatus")))).count();
        long low = cards.stream().filter(c -> "LOW".equals(String.valueOf(c.get("activityLevel")))
                && !"DRAFT".equals(String.valueOf(c.get("lifecycleStatus")))).count();
        long dormant = cards.stream().filter(c -> "DORMANT".equals(String.valueOf(c.get("activityLevel")))).count();
        long published = cards.stream().filter(c -> "PUBLISHED".equals(String.valueOf(c.get("lifecycleStatus")))).count();
        List<Map<String, Object>> applications = applicationMapper.listByCompany(recruiter.getCompanyId(), null);
        if (!Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())) {
            java.util.Set<Long> visibleJobIds = jobAccessService.visibleJobIds(recruiter);
            applications = applications.stream()
                    .filter(application -> visibleJobIds.contains(asLong(application.get("jobId"))))
                    .toList();
        }
        long pending = applications.stream().filter(a -> "SUBMITTED".equals(String.valueOf(a.get("status")))).count();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("publishedJobs", published);
        result.put("draftJobs", draft);
        result.put("activeJobs", active);
        result.put("lowActivityJobs", low);
        result.put("dormantJobs", dormant);
        result.put("pendingApplications", pending);
        result.put("activePenalties", moderationMapper.countActivePenaltyByCompany(recruiter.getCompanyId(), LocalDateTime.now()));
        return result;
    }

    // 方法说明：guardRestricted：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void guardRestricted(Long companyId) {
        long active = moderationMapper.countActivePenaltyByCompany(companyId, LocalDateTime.now());
        if (active > 0) {
            throw new BizException(403, 40302, "企业招聘功能当前受限，请查看处罚记录并申诉");
        }
    }

    private RecruiterProfile requireRecruiter(AuthUser user) {
        if (user == null || user.recruiterId() == null) {
            throw BizException.forbidden("仅招聘者可操作");
        }
        RecruiterProfile recruiter = companyMapper.findRecruiterById(user.recruiterId());
        if (recruiter == null || recruiter.getCompanyId() == null) {
            throw BizException.forbidden("招聘者未绑定企业");
        }
        return recruiter;
    }

    private Job requireOwnedJob(Long jobId, RecruiterProfile recruiter) {
        Job job = jobMapper.findJobById(jobId);
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        jobAccessService.requireAccess(job, recruiter);
        return job;
    }

    private Job requireEditableJob(Long jobId, RecruiterProfile recruiter) {
        Job job = jobMapper.findJobById(jobId);
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        jobAccessService.requireEdit(job, recruiter);
        return job;
    }

    private Long companyIdOf(Job job) {
        return job.getCompanyId();
    }

    private String toJson(List<String> values) {
        if (values == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(values);
        } catch (Exception e) {
            throw BizException.badRequest("数据格式错误");
        }
    }
}
