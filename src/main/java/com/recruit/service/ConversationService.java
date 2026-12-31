/*
 * 文件说明：会话消息服务：会话查询与创建、文本/在线简历/附件/索取简历消息、通知、有效操作和候选人活跃时间。
 * 主要公开能力：findConversation、listByCandidateAndCompany、ensureConversation、backfillMissing、list、messages、send、requestResumeAttachment、sendOnlineResume、sendResumeAttachment、downloadResumeAttachment。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.common.BizException;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.CandidateResumeVersion;
import com.recruit.domain.ChatMessage;
import com.recruit.domain.Conversation;
import com.recruit.domain.FileObject;
import com.recruit.domain.Job;
import com.recruit.domain.RecruiterProfile;
import com.recruit.mapper.ApplicationMapper;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.ConversationMapper;
import com.recruit.mapper.JobMapper;
import com.recruit.mapper.MessageMapper;
import com.recruit.mapper.ModerationMapper;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
public class ConversationService {

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final JobMapper jobMapper;
    private final CompanyMapper companyMapper;
    private final ApplicationMapper applicationMapper;
    private final ActivityService activityService;
    private final ModerationMapper moderationMapper;
    private final UserMapper userMapper;
    private final NotificationService notificationService;
    private final JobAccessService jobAccessService;
    private final ResumeSnapshotService resumeSnapshotService;
    private final FileStorageService fileStorageService;
    private final ObjectMapper objectMapper;
    private final CandidateResumeService candidateResumeService;
    private final SensitiveContentService sensitiveContentService;
    @Value("${app.messages.retention-days:30}")
    private int messageRetentionDays;

    public ConversationService(ConversationMapper conversationMapper, MessageMapper messageMapper,
                               JobMapper jobMapper, CompanyMapper companyMapper,
                               ApplicationMapper applicationMapper, ActivityService activityService,
                               ModerationMapper moderationMapper, UserMapper userMapper,
                               NotificationService notificationService, JobAccessService jobAccessService,
                               ResumeSnapshotService resumeSnapshotService, FileStorageService fileStorageService,
                               ObjectMapper objectMapper, CandidateResumeService candidateResumeService,
                               SensitiveContentService sensitiveContentService) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.jobMapper = jobMapper;
        this.companyMapper = companyMapper;
        this.applicationMapper = applicationMapper;
        this.activityService = activityService;
        this.moderationMapper = moderationMapper;
        this.userMapper = userMapper;
        this.notificationService = notificationService;
        this.jobAccessService = jobAccessService;
        this.resumeSnapshotService = resumeSnapshotService;
        this.fileStorageService = fileStorageService;
        this.objectMapper = objectMapper;
        this.candidateResumeService = candidateResumeService;
        this.sensitiveContentService = sensitiveContentService;
    }

    // 方法说明：findConversation：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public Conversation findConversation(Long jobId, Long candidateId) {
        return conversationMapper.findByJobAndCandidate(jobId, candidateId);
    }

    // 方法说明：listByCandidateAndCompany：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public List<Map<String, Object>> listByCandidateAndCompany(Long candidateId, Long companyId) {
        return conversationMapper.listByCandidateAndCompany(candidateId, companyId);
    }

    // 方法说明：ensureConversation：更新、同步或初始化对应数据；保持已有业务约束。
    public Conversation ensureConversation(Long jobId, Long candidateId, Long recruiterId) {
        Conversation existing = conversationMapper.findByJobAndCandidate(jobId, candidateId);
        if (existing != null) {
            return existing;
        }
        Conversation conversation = new Conversation();
        conversation.setJobId(jobId);
        conversation.setCandidateId(candidateId);
        conversation.setRecruiterId(recruiterId);
        try {
            conversationMapper.insertConversation(conversation);
            return conversation;
        } catch (DuplicateKeyException e) {
            return conversationMapper.findByJobAndCandidate(jobId, candidateId);
        }
    }

    // 方法说明：backfillMissing：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void backfillMissing() {
        try {
            conversationMapper.backfillMissingConversations(
                    LocalDateTime.now().minusDays(Math.max(1, messageRetentionDays)));
        } catch (Exception e) {
            log.warn("Conversation backfill failed: {}", e.getMessage());
        }
    }

    // 方法说明：list：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public List<Map<String, Object>> list(AuthUser user) {
        if ("CANDIDATE".equals(user.role())) {
            return conversationMapper.listForCandidate(user.candidateId(), user.userId());
        }
        if ("RECRUITER".equals(user.role())) {
            List<Map<String, Object>> list = conversationMapper.listForRecruiter(user.companyId(), user.userId());
            RecruiterProfile recruiter = companyMapper.findRecruiterById(user.recruiterId());
            if (recruiter == null || Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())) {
                return list;
            }
            java.util.Set<Long> visibleJobIds = jobAccessService.visibleJobIds(recruiter);
            return list.stream()
                    .filter(item -> visibleJobIds.contains(asLong(item.get("jobId"))))
                    .toList();
        }
        throw BizException.forbidden("仅求职者或招聘者可使用消息");
    }

    // 方法说明：messages：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public List<Map<String, Object>> messages(Long conversationId, AuthUser user) {
        Conversation conversation = requireConversation(conversationId);
        Job job = jobMapper.findJobById(conversation.getJobId());
        assertParticipant(conversation, job, user);
        messageMapper.markRead(conversationId, user.userId(), LocalDateTime.now());
        List<Map<String, Object>> messages = messageMapper.listByConversation(conversationId);
        for (Map<String, Object> message : messages) {
            message.put("mine", Objects.equals(asLong(message.get("senderUserId")), user.userId()));
        }
        return messages;
    }

    // 方法说明：发送消息：写入消息、更新会话/通知，并维护相关活跃时间。
    @Transactional
    public Map<String, Object> send(Long conversationId, String content, AuthUser user) {
        if (content == null || content.trim().isEmpty()) {
            throw BizException.badRequest("消息内容不能为空");
        }
        String text = content.trim();
        if (text.length() > 2000) {
            throw BizException.badRequest("单条消息不能超过 2000 字");
        }
        Conversation conversation = requireConversation(conversationId);
        Job job = jobMapper.findJobById(conversation.getJobId());
        assertParticipant(conversation, job, user);
        if ("RECRUITER".equals(user.role()) && job != null) {
            long active = moderationMapper.countActivePenaltyByCompany(job.getCompanyId(), LocalDateTime.now());
            if (active > 0) {
                throw new BizException(403, 40302, "企业招聘功能当前受限，请查看处罚记录并申诉");
            }
        }
        sensitiveContentService.requireAllowed(text);

        LocalDateTime now = LocalDateTime.now();
        ChatMessage message = new ChatMessage();
        message.setConversationId(conversationId);
        message.setSenderUserId(user.userId());
        message.setSenderRole(user.role());
        message.setContent(text);
        message.setContentType("TEXT");
        message.setRiskStatus("NORMAL");
        messageMapper.insertMessage(message);
        conversationMapper.updateLastMessage(conversationId, now);
        if ("CANDIDATE".equals(user.role()) && user.candidateId() != null) {
            userMapper.updateCandidateLastActive(user.candidateId());
        }

        if ("RECRUITER".equals(user.role()) && job != null) {
            applicationMapper.markResponded(job.getId(), conversation.getCandidateId(), now);
            activityService.effectiveAction(job.getId());
            if (user.recruiterId() != null) {
                companyMapper.updateRecruiterEffective(user.recruiterId(), now);
            }
        }
        notifyRecipient(conversation, user, job, text);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", message.getId());
        result.put("conversationId", conversationId);
        result.put("senderUserId", user.userId());
        result.put("senderRole", user.role());
        result.put("content", text);
        result.put("createdAt", now);
        result.put("mine", true);
        return result;
    }

    // 方法说明：招聘者索取附件简历：校验权限并写入索取消息。
    @Transactional
    public Map<String, Object> requestResumeAttachment(Long conversationId, String note, AuthUser user) {
        if (user == null || !"RECRUITER".equals(user.role())) {
            throw BizException.forbidden("仅招聘者可索取附件简历");
        }
        Conversation conversation = requireConversation(conversationId);
        Job job = jobMapper.findJobById(conversation.getJobId());
        assertParticipant(conversation, job, user);
        if (job != null) {
            long active = moderationMapper.countActivePenaltyByCompany(job.getCompanyId(), LocalDateTime.now());
            if (active > 0) {
                throw new BizException(403, 40302, "企业招聘功能当前受限，请查看处罚记录并申诉");
            }
        }
        String text = note == null ? "" : note.trim();
        if (text.length() > 500) {
            throw BizException.badRequest("索取说明不能超过 500 字");
        }
        if (text.isEmpty()) {
            text = "招聘者希望查看您的附件简历，请发送一份附件简历。";
        }
        sensitiveContentService.requireAllowed(text);
        LocalDateTime now = LocalDateTime.now();
        ChatMessage message = new ChatMessage();
        message.setConversationId(conversationId);
        message.setSenderUserId(user.userId());
        message.setSenderRole(user.role());
        message.setContent(text);
        message.setContentType("RESUME_REQUEST");
        message.setRiskStatus("NORMAL");
        messageMapper.insertMessage(message);
        conversationMapper.updateLastMessage(conversationId, now);
        notifyRecipient(conversation, user, job, text);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", message.getId());
        result.put("conversationId", conversationId);
        result.put("senderUserId", user.userId());
        result.put("senderRole", user.role());
        result.put("content", text);
        result.put("contentType", "RESUME_REQUEST");
        result.put("createdAt", now);
        result.put("mine", true);
        return result;
    }

    // 方法说明：发送在线简历消息并更新会话和通知。
    @Transactional
    public Map<String, Object> sendOnlineResume(Long conversationId, Long versionId, AuthUser user) {
        if (user == null || !"CANDIDATE".equals(user.role())) {
            throw BizException.forbidden("仅求职者可以发送在线简历");
        }
        Conversation conversation = requireConversation(conversationId);
        Job job = jobMapper.findJobById(conversation.getJobId());
        assertParticipant(conversation, job, user);
        CandidateProfile candidate = userMapper.findCandidateById(conversation.getCandidateId());
        if (candidate == null) {
            throw BizException.notFound("候选人档案不存在");
        }
        candidateResumeService.ensureDefault(candidate);
        CandidateResumeVersion version = candidateResumeService.resolveVersion(candidate.getId(), versionId);
        if (!resumeSnapshotService.hasOnlineResumeContent(version)) {
            throw BizException.conflict("请先完善在线简历后再发送");
        }
        LocalDateTime now = LocalDateTime.now();
        ChatMessage message = new ChatMessage();
        message.setConversationId(conversationId);
        message.setSenderUserId(user.userId());
        message.setSenderRole(user.role());
        message.setContent(resumeSnapshotService.build(candidate, version));
        message.setContentType("ONLINE_RESUME");
        message.setRiskStatus("NORMAL");
        messageMapper.insertMessage(message);
        conversationMapper.updateLastMessage(conversationId, now);
        if (user.candidateId() != null) {
            userMapper.updateCandidateLastActive(user.candidateId());
        }
        notifyRecipient(conversation, user, job, "[在线简历]");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", message.getId());
        result.put("conversationId", conversationId);
        result.put("senderUserId", user.userId());
        result.put("senderRole", user.role());
        result.put("contentType", "ONLINE_RESUME");
        result.put("createdAt", now);
        result.put("mine", true);
        return result;
    }

    // 方法说明：发送附件简历消息并更新会话和通知。
    @Transactional
    public Map<String, Object> sendResumeAttachment(Long conversationId, Long versionId, AuthUser user) {
        if (user == null || !"CANDIDATE".equals(user.role())) {
            throw BizException.forbidden("仅求职者可以发送简历附件");
        }
        Conversation conversation = requireConversation(conversationId);
        Job job = jobMapper.findJobById(conversation.getJobId());
        assertParticipant(conversation, job, user);
        CandidateProfile candidate = userMapper.findCandidateById(conversation.getCandidateId());
        if (candidate == null) {
            throw BizException.notFound("候选人档案不存在");
        }
        candidateResumeService.ensureDefault(candidate);
        CandidateResumeVersion version = candidateResumeService.resolveVersion(candidate.getId(), versionId);
        if (!resumeSnapshotService.hasResumeAttachment(version)) {
            throw BizException.conflict("该简历版本还没有上传附件");
        }
        LocalDateTime now = LocalDateTime.now();
        ChatMessage message = new ChatMessage();
        message.setConversationId(conversationId);
        message.setSenderUserId(user.userId());
        message.setSenderRole(user.role());
        message.setContent(resumeSnapshotService.buildAttachment(version));
        message.setContentType("RESUME_ATTACHMENT");
        message.setRiskStatus("NORMAL");
        messageMapper.insertMessage(message);
        conversationMapper.updateLastMessage(conversationId, now);
        if (user.candidateId() != null) {
            userMapper.updateCandidateLastActive(user.candidateId());
        }
        notifyRecipient(conversation, user, job, "[简历附件]");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", message.getId());
        result.put("conversationId", conversationId);
        result.put("senderUserId", user.userId());
        result.put("senderRole", user.role());
        result.put("contentType", "RESUME_ATTACHMENT");
        result.put("createdAt", now);
        result.put("mine", true);
        return result;
    }

    // 方法说明：downloadResumeAttachment：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public AttachmentDownload downloadResumeAttachment(Long conversationId, Long messageId, AuthUser user) {
        Conversation conversation = requireConversation(conversationId);
        Job job = jobMapper.findJobById(conversation.getJobId());
        assertParticipant(conversation, job, user);
        ChatMessage message = messageMapper.findById(messageId);
        if (message == null || !conversationId.equals(message.getConversationId())
                || !"RESUME_ATTACHMENT".equals(message.getContentType())) {
            throw BizException.notFound("简历附件不存在");
        }
        Long fileId;
        try {
            Map<String, Object> payload = objectMapper.readValue(message.getContent(),
                    new TypeReference<Map<String, Object>>() {
                    });
            Object value = payload.get("fileId");
            fileId = value instanceof Number number ? number.longValue() : null;
        } catch (Exception e) {
            throw BizException.notFound("简历附件不存在");
        }
        if (fileId == null) {
            throw BizException.notFound("简历附件不存在");
        }
        FileObject file = fileStorageService.findOrThrow(fileId);
        return new AttachmentDownload(file.getOriginalName(), file.getMimeType(),
                fileStorageService.loadGranted(fileId));
    }

    public record AttachmentDownload(String fileName, String mimeType, Resource resource) {
    }

    private void notifyRecipient(Conversation conversation, AuthUser sender, Job job, String text) {
        String preview = text.length() > 80 ? text.substring(0, 80) + "…" : text;
        String jobTitle = job == null ? "岗位沟通" : job.getTitle();
        if ("CANDIDATE".equals(sender.role())) {
            RecruiterProfile recruiter = companyMapper.findRecruiterById(conversation.getRecruiterId());
            if (recruiter != null) {
                notificationService.notify(recruiter.getUserId(), "MESSAGE", "收到新消息",
                        "候选人（" + jobTitle + "）：" + preview, "/messages");
            }
        } else {
            CandidateProfile candidate = userMapper.findCandidateById(conversation.getCandidateId());
            if (candidate != null) {
                notificationService.notify(candidate.getUserId(), "MESSAGE", "收到招聘者消息",
                        jobTitle + "：" + preview, "/messages");
            }
        }
    }

    private Conversation requireConversation(Long id) {
        Conversation conversation = conversationMapper.findById(id);
        if (conversation == null) {
            throw BizException.notFound("会话不存在");
        }
        return conversation;
    }

    private void assertParticipant(Conversation conversation, Job job, AuthUser user) {
        if ("CANDIDATE".equals(user.role())) {
            if (Objects.equals(conversation.getCandidateId(), user.candidateId())) {
                return;
            }
        } else if ("RECRUITER".equals(user.role())) {
            if (job != null) {
                jobAccessService.requireAccess(user, job);
                return;
            }
        }
        throw BizException.forbidden("无权访问该会话");
    }

    private Long asLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        return Long.parseLong(value.toString());
    }
}
