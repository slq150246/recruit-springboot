/*
 * 文件说明：面试业务：创建、改期、确认/拒绝、完成/未到场/取消、状态校验、通知和权限。
 * 主要公开能力：createFromConversation、create、update、respond、requestReschedule、resolveReschedule、list。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.CandidateResumeVersion;
import com.recruit.domain.Conversation;
import com.recruit.domain.Job;
import com.recruit.domain.JobApplication;
import com.recruit.domain.JobInterview;
import com.recruit.domain.JobInterviewReschedule;
import com.recruit.domain.RecruiterProfile;
import com.recruit.dto.Dtos;
import com.recruit.mapper.ApplicationMapper;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.ConversationMapper;
import com.recruit.mapper.InterviewMapper;
import com.recruit.mapper.InterviewRescheduleMapper;
import com.recruit.mapper.JobMapper;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Service
public class InterviewService {

    private static final Set<String> LOCATION_TYPES = Set.of("ONLINE", "ONSITE", "PHONE");
    private static final Set<String> RECRUITER_ACTIONS = Set.of("CANCELED", "COMPLETED", "NO_SHOW");

    private final InterviewMapper interviewMapper;
    private final InterviewRescheduleMapper interviewRescheduleMapper;
    private final ApplicationMapper applicationMapper;
    private final JobMapper jobMapper;
    private final JobService jobService;
    private final UserMapper userMapper;
    private final CompanyMapper companyMapper;
    private final NotificationService notificationService;
    private final JobAccessService jobAccessService;
    private final ConversationMapper conversationMapper;
    private final CandidateResumeService candidateResumeService;
    private final ResumeSnapshotService resumeSnapshotService;

    public InterviewService(InterviewMapper interviewMapper, InterviewRescheduleMapper interviewRescheduleMapper,
                            ApplicationMapper applicationMapper, JobMapper jobMapper, JobService jobService,
                            UserMapper userMapper, CompanyMapper companyMapper,
                            NotificationService notificationService, JobAccessService jobAccessService,
                            ConversationMapper conversationMapper, CandidateResumeService candidateResumeService,
                            ResumeSnapshotService resumeSnapshotService) {
        this.interviewMapper = interviewMapper;
        this.interviewRescheduleMapper = interviewRescheduleMapper;
        this.applicationMapper = applicationMapper;
        this.jobMapper = jobMapper;
        this.jobService = jobService;
        this.userMapper = userMapper;
        this.companyMapper = companyMapper;
        this.notificationService = notificationService;
        this.jobAccessService = jobAccessService;
        this.conversationMapper = conversationMapper;
        this.candidateResumeService = candidateResumeService;
        this.resumeSnapshotService = resumeSnapshotService;
    }

    /**
     * Schedule an interview from a recruiter-initiated conversation. The candidate
     * may not have applied yet, so create an INVITE application record on demand.
     */
    @Transactional
    public Map<String, Object> createFromConversation(Long conversationId, Dtos.InterviewCreateRequest req,
                                                       AuthUser user) {
        if (user == null || user.recruiterId() == null || user.companyId() == null) {
            throw BizException.forbidden("仅招聘者可发起面试");
        }
        Conversation conversation = conversationId == null ? null : conversationMapper.findById(conversationId);
        if (conversation == null) {
            throw BizException.notFound("会话不存在");
        }
        Job job = jobMapper.findJobById(conversation.getJobId());
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        jobAccessService.requireAccess(user, job);
        JobApplication application = applicationMapper.findByJobAndCandidate(job.getId(), conversation.getCandidateId());
        if (application == null) {
            CandidateProfile profile = userMapper.findCandidateById(conversation.getCandidateId());
            if (profile == null) {
                throw BizException.notFound("候选人档案不存在");
            }
            CandidateResumeVersion version = candidateResumeService.ensureDefault(profile);
            JobApplication invited = new JobApplication();
            invited.setJobId(job.getId());
            invited.setCandidateId(conversation.getCandidateId());
            invited.setResumeSnapshot(resumeSnapshotService.build(profile, version));
            invited.setStatus("SCREENING");
            invited.setSource("INVITE");
            applicationMapper.insertApplication(invited);
            application = applicationMapper.findById(invited.getId());
        }
        if (application == null) {
            throw BizException.conflict("无法创建候选人的应聘记录");
        }
        return create(application.getId(), req, user);
    }

    // 方法说明：create：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> create(Long applicationId, Dtos.InterviewCreateRequest req, AuthUser user) {
        RecruiterContext context = requireRecruiterApplication(applicationId, user);
        if ("WITHDRAWN".equals(context.application.getStatus())) {
            throw BizException.conflict("候选人已撤回投递");
        }
        LocalDateTime scheduledAt = req == null ? null : req.scheduledAt();
        if (scheduledAt == null || scheduledAt.isBefore(LocalDateTime.now())) {
            throw BizException.badRequest("面试时间必须晚于当前时间");
        }
        int duration = req.durationMin() == null ? 60 : req.durationMin();
        if (duration < 15 || duration > 480) {
            throw BizException.badRequest("面试时长需在 15-480 分钟之间");
        }
        String locationType = normalize(req.locationType(), Set.of("ONLINE", "ONSITE", "PHONE"), "ONLINE");
        String location = req.location() == null ? null : req.location().trim();
        if (!"ONLINE".equals(locationType) && (location == null || location.isBlank())) {
            throw BizException.badRequest("请填写面试地点或电话号码");
        }
        if (req.note() != null && req.note().length() > 500) {
            throw BizException.badRequest("面试备注不能超过 500 字");
        }

        JobInterview interview = new JobInterview();
        interview.setApplicationId(applicationId);
        interview.setJobId(context.job.getId());
        interview.setCandidateId(context.application.getCandidateId());
        interview.setCompanyId(context.job.getCompanyId());
        interview.setRecruiterId(context.job.getRecruiterId());
        interview.setRoundNo(req.roundNo() == null ? 1 : Math.max(1, req.roundNo()));
        interview.setScheduledAt(scheduledAt);
        interview.setDurationMin(duration);
        interview.setLocationType(locationType);
        interview.setLocation(location);
        interview.setStatus("PROPOSED");
        interview.setNote(req.note());
        interview.setCreatedByUserId(user.userId());
        interviewMapper.insertInterview(interview);

        jobService.transitionApplication(applicationId,
                new Dtos.TransitionRequest("INTERVIEW", "面试已安排"), user);
        notifyCandidate(interview, context.job, "收到面试邀请", "面试时间：" + interview.getScheduledAt());

        return Map.of("interviewId", interview.getId(), "status", interview.getStatus(),
                "scheduledAt", interview.getScheduledAt());
    }

    // 方法说明：update：更新、同步或初始化对应数据；保持已有业务约束。
    @Transactional
    public Map<String, Object> update(Long interviewId, Dtos.InterviewUpdateRequest req, AuthUser user) {
        JobInterview interview = requireInterview(interviewId);
        Job job = requireCompanyInterview(interview, user);
        if (req == null) {
            throw BizException.badRequest("请求内容为空");
        }
        boolean rescheduled = req.scheduledAt() != null;
        if (rescheduled) {
            if (req.scheduledAt().isBefore(LocalDateTime.now())) {
                throw BizException.badRequest("改期时间必须晚于当前时间");
            }
            interview.setScheduledAt(req.scheduledAt());
            interview.setStatus("PROPOSED");
            interview.setConfirmedAt(null);
        }
        if (req.status() != null) {
            String status = req.status().trim().toUpperCase();
            if (!RECRUITER_ACTIONS.contains(status)) {
                throw BizException.badRequest("招聘者可设置的状态为 CANCELED / COMPLETED / NO_SHOW");
            }
            interview.setStatus(status);
        }
        if (req.durationMin() != null) {
            if (req.durationMin() < 15 || req.durationMin() > 480) {
                throw BizException.badRequest("面试时长需在 15-480 分钟之间");
            }
            interview.setDurationMin(req.durationMin());
        }
        if (req.locationType() != null) {
            interview.setLocationType(normalize(req.locationType(), LOCATION_TYPES, interview.getLocationType()));
        }
        if (req.location() != null) {
            interview.setLocation(req.location().trim());
        }
        if (req.note() != null) {
            if (req.note().length() > 500) {
                throw BizException.badRequest("面试备注不能超过 500 字");
            }
            interview.setNote(req.note());
        }
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        if (rescheduled) {
            JobInterviewReschedule pending = interviewRescheduleMapper.findPendingByInterview(interviewId);
            if (pending != null) {
                interviewRescheduleMapper.updateResolve(pending.getId(), "REJECTED", user.userId(), LocalDateTime.now());
                notifyCandidate(interview, job, "面试改期申请已失效",
                        "招聘者已调整面试时间，请查看最新安排");
            }
        }
        interviewMapper.updateInterview(interview);
        String title = rescheduled ? "面试改期" : "面试状态更新";
        String content = rescheduled ? "面试时间调整为：" + interview.getScheduledAt()
                : "面试状态：" + interviewStatusLabel(interview.getStatus());
        notifyCandidate(interview, job, title, content);
        return Map.of("interviewId", interview.getId(), "status", interview.getStatus(),
                "scheduledAt", interview.getScheduledAt());
    }

    // 方法说明：respond：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> respond(Long interviewId, Dtos.InterviewRespondRequest req, AuthUser user) {
        JobInterview interview = requireInterview(interviewId);
        if (user.candidateId() == null || !Objects.equals(interview.getCandidateId(), user.candidateId())) {
            throw BizException.forbidden("无权确认该面试");
        }
        if (!"PROPOSED".equals(interview.getStatus())) {
            throw BizException.conflict("该面试已经确认或已结束");
        }
        if (req == null || req.decision() == null) {
            throw BizException.badRequest("缺少确认结果");
        }
        String decision = req.decision().trim().toUpperCase();
        if ("CONFIRM".equals(decision)) {
            interview.setStatus("CONFIRMED");
            interview.setConfirmedAt(LocalDateTime.now());
        } else if ("DECLINE".equals(decision)) {
            interview.setStatus("DECLINED");
            JobApplication application = applicationMapper.findById(interview.getApplicationId());
            if (application != null && "INTERVIEW".equals(application.getStatus())) {
                LocalDateTime now = LocalDateTime.now();
                applicationMapper.updateStatus(application.getId(), "DECLINED", now, now);
            }
        } else {
            throw BizException.badRequest("仅支持 CONFIRM 或 DECLINE");
        }
        interviewMapper.updateInterview(interview);
        RecruiterProfile recruiter = companyMapper.findRecruiterById(interview.getRecruiterId());
        if (recruiter != null) {
            notificationService.notify(recruiter.getUserId(), "INTERVIEW",
                    "CONFIRMED".equals(interview.getStatus()) ? "候选人已确认面试" : "候选人已拒绝面试",
                    "候选人" + (interview.getStatus().equals("CONFIRMED") ? "确认" : "拒绝")
                            + "了面试邀请，时间：" + interview.getScheduledAt(), "/interviews");
        }
        return Map.of("interviewId", interview.getId(), "status", interview.getStatus());
    }

    // 方法说明：requestReschedule：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> requestReschedule(Long interviewId, Dtos.InterviewRescheduleRequest req, AuthUser user) {
        JobInterview interview = requireInterview(interviewId);
        if (user == null || user.candidateId() == null || !Objects.equals(interview.getCandidateId(), user.candidateId())) {
            throw BizException.forbidden("无权申请该面试改期");
        }
        if (!"CONFIRMED".equals(interview.getStatus())) {
            throw BizException.conflict("只有已确认的面试可以申请改期");
        }
        if (req == null || req.proposedAt() == null) {
            throw BizException.badRequest("请选择新的面试时间");
        }
        if (req.proposedAt().isBefore(LocalDateTime.now())) {
            throw BizException.badRequest("新的面试时间必须晚于当前时间");
        }
        if (interview.getScheduledAt() != null && interview.getScheduledAt().equals(req.proposedAt())) {
            throw BizException.badRequest("新的面试时间不能和原时间相同");
        }
        String reason = req.reason() == null ? null : req.reason().trim();
        if (reason != null && reason.length() > 500) {
            throw BizException.badRequest("改期原因不能超过 500 字");
        }
        if (interviewRescheduleMapper.findPendingByInterview(interviewId) != null) {
            throw BizException.conflict("已有待处理的改期申请，请等待招聘者回复");
        }
        JobInterviewReschedule reschedule = new JobInterviewReschedule();
        reschedule.setInterviewId(interviewId);
        reschedule.setRequestedByUserId(user.userId());
        reschedule.setProposedAt(req.proposedAt());
        reschedule.setReason(reason == null || reason.isBlank() ? null : reason);
        reschedule.setStatus("PENDING");
        interviewRescheduleMapper.insertReschedule(reschedule);
        RecruiterProfile recruiter = companyMapper.findRecruiterById(interview.getRecruiterId());
        if (recruiter != null) {
            notificationService.notify(recruiter.getUserId(), "INTERVIEW",
                    "候选人申请面试改期",
                    "候选人申请将面试调整到 " + req.proposedAt()
                            + (reschedule.getReason() == null ? "" : "，原因：" + reschedule.getReason()),
                    "/interviews");
        }
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("rescheduleId", reschedule.getId());
        result.put("interviewId", interviewId);
        result.put("proposedAt", reschedule.getProposedAt());
        result.put("status", reschedule.getStatus());
        return result;
    }

    // 方法说明：resolveReschedule：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    @Transactional
    public Map<String, Object> resolveReschedule(Long requestId,
                                                 Dtos.InterviewRescheduleResolveRequest req,
                                                 AuthUser user) {
        JobInterviewReschedule reschedule = interviewRescheduleMapper.findById(requestId);
        if (reschedule == null) {
            throw BizException.notFound("改期申请不存在");
        }
        if (!"PENDING".equals(reschedule.getStatus())) {
            throw BizException.conflict("该改期申请已处理");
        }
        JobInterview interview = requireInterview(reschedule.getInterviewId());
        Job job = requireCompanyInterview(interview, user);
        if (req == null || req.decision() == null) {
            throw BizException.badRequest("缺少改期处理结果");
        }
        String decision = req.decision().trim().toUpperCase();
        if ("ACCEPT".equals(decision)) {
            if (reschedule.getProposedAt().isBefore(LocalDateTime.now())) {
                throw BizException.conflict("改期时间已经过期，请候选人重新申请");
            }
            LocalDateTime now = LocalDateTime.now();
            interview.setScheduledAt(reschedule.getProposedAt());
            interview.setStatus("CONFIRMED");
            interview.setConfirmedAt(now);
            interviewMapper.updateInterview(interview);
            interviewRescheduleMapper.updateResolve(reschedule.getId(), "ACCEPTED", user.userId(), now);
            notifyCandidate(interview, job, "面试改期申请已通过",
                    "面试时间已调整为 " + interview.getScheduledAt());
        } else if ("REJECT".equals(decision)) {
            interviewRescheduleMapper.updateResolve(reschedule.getId(), "REJECTED", user.userId(), LocalDateTime.now());
            notifyCandidate(interview, job, "面试改期申请未通过",
                    "请按原时间参加面试：" + interview.getScheduledAt());
        } else {
            throw BizException.badRequest("仅支持 ACCEPT / REJECT");
        }
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("rescheduleId", reschedule.getId());
        result.put("status", "ACCEPT".equals(decision) ? "ACCEPTED" : "REJECTED");
        result.put("scheduledAt", interview.getScheduledAt());
        return result;
    }

    // 方法说明：list：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public List<Map<String, Object>> list(AuthUser user) {
        if ("CANDIDATE".equals(user.role())) {
            return interviewMapper.listByCandidate(user.candidateId());
        }
        if ("RECRUITER".equals(user.role())) {
            List<Map<String, Object>> list = interviewMapper.listByCompany(user.companyId());
            RecruiterProfile recruiter = companyMapper.findRecruiterById(user.recruiterId());
            if (recruiter == null || Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())) {
                return list;
            }
            java.util.Set<Long> visibleJobIds = jobAccessService.visibleJobIds(recruiter);
            return list.stream()
                    .filter(item -> {
                        Object jobId = item.get("jobId");
                        return jobId instanceof Number n && visibleJobIds.contains(n.longValue());
                    })
                    .toList();
        }
        throw BizException.forbidden("仅求职者或招聘者可查看面试");
    }

    private void notifyCandidate(JobInterview interview, Job job, String title, String content) {
        CandidateProfile candidate = userMapper.findCandidateById(interview.getCandidateId());
        if (candidate != null) {
            notificationService.notify(candidate.getUserId(), "INTERVIEW", title,
                    "「" + (job == null ? "岗位" : job.getTitle()) + "」" + content, "/interviews");
        }
    }

    private String interviewStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PROPOSED" -> "待确认";
            case "CONFIRMED" -> "已确认";
            case "DECLINED" -> "已拒绝";
            case "CANCELED" -> "已取消";
            case "COMPLETED" -> "已完成";
            case "NO_SHOW" -> "未到场";
            default -> status;
        };
    }

    private RecruiterContext requireRecruiterApplication(Long applicationId, AuthUser user) {
        if (user == null || user.recruiterId() == null || user.companyId() == null) {
            throw BizException.forbidden("仅招聘者可发起面试");
        }
        JobApplication application = applicationMapper.findById(applicationId);
        if (application == null) {
            throw BizException.notFound("投递不存在");
        }
        Job job = jobMapper.findJobById(application.getJobId());
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        jobAccessService.requireAccess(user, job);
        return new RecruiterContext(application, job);
    }

    private JobInterview requireInterview(Long id) {
        JobInterview interview = interviewMapper.findById(id);
        if (interview == null) {
            throw BizException.notFound("面试不存在");
        }
        return interview;
    }

    private Job requireCompanyInterview(JobInterview interview, AuthUser user) {
        if (user == null || user.companyId() == null) {
            throw BizException.forbidden("仅招聘者可修改面试");
        }
        Job job = jobMapper.findJobById(interview.getJobId());
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        jobAccessService.requireAccess(user, job);
        return job;
    }

    private String normalize(String value, Set<String> allowed, String defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        String normalized = value.trim().toUpperCase();
        if (!allowed.contains(normalized)) {
            throw BizException.badRequest("不支持的面试方式");
        }
        return normalized;
    }

    private record RecruiterContext(JobApplication application, Job job) {
    }
}
