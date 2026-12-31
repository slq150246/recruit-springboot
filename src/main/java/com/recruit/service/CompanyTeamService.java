/*
 * 文件说明：企业团队服务：邀请码、加入公司、待激活、管理员/HR 角色、成员移除和岗位交接。
 * 主要公开能力：team、createInvite、removeMember、activateMember、changeRole、joinCompany、validateInvite、markUsed。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import com.recruit.domain.Company;
import com.recruit.domain.CompanyInvite;
import com.recruit.domain.RecruiterProfile;
import com.recruit.mapper.CompanyInviteMapper;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.JobCollaboratorMapper;
import com.recruit.mapper.TeamHandoverMapper;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class CompanyTeamService {

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();

    private final CompanyMapper companyMapper;
    private final CompanyInviteMapper inviteMapper;
    private final UserMapper userMapper;
    private final TeamHandoverMapper handoverMapper;
    private final JobCollaboratorMapper jobCollaboratorMapper;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public CompanyTeamService(CompanyMapper companyMapper, CompanyInviteMapper inviteMapper,
                              UserMapper userMapper, TeamHandoverMapper handoverMapper,
                              JobCollaboratorMapper jobCollaboratorMapper,
                              AuditService auditService, NotificationService notificationService) {
        this.companyMapper = companyMapper;
        this.inviteMapper = inviteMapper;
        this.userMapper = userMapper;
        this.handoverMapper = handoverMapper;
        this.jobCollaboratorMapper = jobCollaboratorMapper;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    // 方法说明：team：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> team(AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        Company company = companyMapper.findCompanyById(recruiter.getCompanyId());
        if (company == null) {
            throw BizException.forbidden("招聘者未绑定企业");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("companyId", company.getId());
        result.put("companyName", company.getName());
        result.put("currentUserId", user.userId());
        result.put("canManage", Boolean.TRUE.equals(recruiter.getIsCompanyAdmin()));
        result.put("members", companyMapper.listTeamMembers(company.getId()));
        if (Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())) {
            CompanyInvite invite = inviteMapper.findActiveByCompany(company.getId());
            result.put("inviteCode", invite == null ? null : invite.getCode());
            result.put("inviteExpiresAt", invite == null ? null : invite.getExpiresAt());
        }
        return result;
    }

    // 方法说明：createInvite：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @Transactional
    public CompanyInvite createInvite(AuthUser user) {
        RecruiterProfile recruiter = requireRecruiter(user);
        if (!Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())) {
            throw BizException.forbidden("仅企业管理员可以邀请招聘成员");
        }
        inviteMapper.revokeActiveByCompany(recruiter.getCompanyId());
        CompanyInvite invite = new CompanyInvite();
        invite.setCompanyId(recruiter.getCompanyId());
        invite.setCreatedByUserId(user.userId());
        invite.setStatus("ACTIVE");
        invite.setExpiresAt(LocalDateTime.now().plusDays(7));
        for (int attempt = 0; attempt < 5; attempt++) {
            invite.setCode(generateCode());
            if (inviteMapper.findByCode(invite.getCode()) == null) {
                inviteMapper.insertInvite(invite);
                return invite;
            }
        }
        throw new BizException(500, 50003, "邀请码生成失败，请重试");
    }

    // 方法说明：removeMember：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @Transactional
    public void removeMember(AuthUser user, Long targetUserId, Long handoverUserId) {
        RecruiterProfile admin = requireRecruiter(user);
        if (!Boolean.TRUE.equals(admin.getIsCompanyAdmin())) {
            throw BizException.forbidden("仅企业管理员可以移除成员");
        }
        if (targetUserId == null || targetUserId.equals(user.userId())) {
            throw BizException.conflict("不能移除当前登录的管理员账号");
        }
        RecruiterProfile target = companyMapper.findRecruiterByUserId(targetUserId);
        if (target == null || !admin.getCompanyId().equals(target.getCompanyId())
                || !("ACTIVE".equals(target.getStatus()) || "PENDING".equals(target.getStatus()))) {
            throw BizException.notFound("团队成员不存在");
        }
        Long handoverId = handoverUserId == null ? user.userId() : handoverUserId;
        RecruiterProfile handover = companyMapper.findRecruiterByUserId(handoverId);
        if (handover == null || !admin.getCompanyId().equals(handover.getCompanyId())
                || !"ACTIVE".equals(handover.getStatus()) || handover.getId().equals(target.getId())) {
            throw BizException.badRequest("请选择有效的岗位交接人");
        }
        int jobs = handoverMapper.reassignJobs(target.getId(), handover.getId());
        int interviews = handoverMapper.reassignInterviews(target.getId(), handover.getId());
        int conversations = handoverMapper.reassignConversations(target.getId(), handover.getId());
        jobCollaboratorMapper.deleteByRecruiter(target.getId());
        companyMapper.updateRecruiterStatus(target.getId(), "REMOVED");
        userMapper.updateUserStatus(targetUserId, "DISABLED");
        auditService.log(user.userId(), user.role(), "COMPANY_MEMBER_REMOVE", "COMPANY", admin.getCompanyId(),
                Map.of("targetUserId", targetUserId, "handoverUserId", handoverId,
                        "jobs", jobs, "interviews", interviews, "conversations", conversations));
    }

    // 方法说明：activateMember：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public void activateMember(AuthUser user, Long targetUserId) {
        RecruiterProfile admin = requireRecruiter(user);
        if (!Boolean.TRUE.equals(admin.getIsCompanyAdmin())) {
            throw BizException.forbidden("仅企业管理员可以激活成员");
        }
        RecruiterProfile target = targetUserId == null ? null : companyMapper.findRecruiterByUserId(targetUserId);
        if (target == null || !admin.getCompanyId().equals(target.getCompanyId())
                || !"PENDING".equals(target.getStatus())) {
            throw BizException.notFound("待激活成员不存在");
        }
        companyMapper.updateRecruiterStatus(target.getId(), "ACTIVE");
        userMapper.updateUserStatus(targetUserId, "ACTIVE");
        auditService.log(user.userId(), user.role(), "COMPANY_MEMBER_ACTIVATE", "COMPANY", admin.getCompanyId(),
                Map.of("targetUserId", targetUserId));
        notificationService.notifyAll(java.util.List.of(targetUserId), "TEAM",
                "招聘账号已激活", "企业管理员已激活你的招聘账号，可以登录使用招聘功能。", "/recruiter");
    }

    // 方法说明：changeRole：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public void changeRole(AuthUser user, Long targetUserId, boolean admin) {
        RecruiterProfile current = requireRecruiter(user);
        if (!Boolean.TRUE.equals(current.getIsCompanyAdmin())) {
            throw BizException.forbidden("仅企业管理员可以调整角色");
        }
        RecruiterProfile target = targetUserId == null ? null : companyMapper.findRecruiterByUserId(targetUserId);
        if (target == null || !current.getCompanyId().equals(target.getCompanyId())
                || !"ACTIVE".equals(target.getStatus())) {
            throw BizException.notFound("团队成员不存在");
        }
        if (!admin && targetUserId.equals(user.userId())) {
            throw BizException.conflict("不能取消自己的企业管理员身份");
        }
        if (!admin && Boolean.TRUE.equals(target.getIsCompanyAdmin())
                && companyMapper.countActiveAdmins(current.getCompanyId()) <= 1) {
            throw BizException.conflict("企业至少需要保留一个管理员");
        }
        companyMapper.updateRecruiterAdmin(target.getId(), admin);
        auditService.log(user.userId(), user.role(), "COMPANY_MEMBER_ROLE", "COMPANY", current.getCompanyId(),
                Map.of("targetUserId", targetUserId, "companyAdmin", admin));
    }

    // 方法说明：joinCompany：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> joinCompany(AuthUser user, String inviteCode) {
        RecruiterProfile current = requireRecruiter(user);
        CompanyInvite invite = validateInvite(inviteCode);
        if (current.getCompanyId().equals(invite.getCompanyId())) {
            throw BizException.conflict("该账号已经在该公司");
        }
        if (handoverMapper.countJobsByRecruiter(current.getId()) > 0) {
            throw BizException.conflict("当前账号还有未交接的岗位，请先由当前公司管理员处理交接");
        }
        boolean hasPendingMember = companyMapper.listTeamMembers(current.getCompanyId()).stream()
                .anyMatch(member -> !String.valueOf(member.get("userId")).equals(String.valueOf(user.userId()))
                        && "PENDING".equals(String.valueOf(member.get("status"))));
        if (hasPendingMember) {
            throw BizException.conflict("当前公司还有待激活成员，请先处理后再加入其他公司");
        }
        if (Boolean.TRUE.equals(current.getIsCompanyAdmin())
                && companyMapper.countActiveAdmins(current.getCompanyId()) <= 1) {
            if (companyMapper.countActiveMembers(current.getCompanyId()) > 1) {
                throw BizException.conflict("当前公司还有其他成员，请先设置其他管理员后再加入新公司");
            }
            if (handoverMapper.countJobsByCompany(current.getCompanyId()) > 0) {
                throw BizException.conflict("当前公司仍有岗位，暂不能直接加入其他公司");
            }
        }
        Long previousCompanyId = current.getCompanyId();
        companyMapper.updateRecruiterCompany(current.getId(), invite.getCompanyId(), false);
        jobCollaboratorMapper.deleteByRecruiter(current.getId());
        userMapper.updateUserStatus(user.userId(), "PENDING");
        if (companyMapper.countActiveMembers(previousCompanyId) == 0) {
            inviteMapper.revokeActiveByCompany(previousCompanyId);
            companyMapper.archiveCompany(previousCompanyId);
        }
        markUsed(invite, user.userId());
        auditService.log(user.userId(), user.role(), "COMPANY_JOIN", "COMPANY", invite.getCompanyId(),
                Map.of("fromCompanyId", current.getCompanyId(), "inviteCode", invite.getCode()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("companyId", invite.getCompanyId());
        result.put("companyName", companyMapper.findCompanyById(invite.getCompanyId()).getName());
        result.put("pending", true);
        result.put("message", "已提交加入申请，等待新公司管理员激活后重新登录");
        return result;
    }

    // 方法说明：validateInvite：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public CompanyInvite validateInvite(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase();
        if (normalized.isBlank()) {
            throw BizException.badRequest("请填写公司邀请码");
        }
        CompanyInvite invite = inviteMapper.findByCode(normalized);
        if (invite == null || !"ACTIVE".equals(invite.getStatus())
                || invite.getExpiresAt() == null || invite.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw BizException.conflict("邀请码无效或已过期，请联系企业管理员重新生成");
        }
        return invite;
    }

    // 方法说明：markUsed：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void markUsed(CompanyInvite invite, Long userId) {
        inviteMapper.markUsed(invite.getId(), userId, LocalDateTime.now());
    }

    private RecruiterProfile requireRecruiter(AuthUser user) {
        RecruiterProfile recruiter = user == null || user.recruiterId() == null
                ? null : companyMapper.findRecruiterById(user.recruiterId());
        if (recruiter == null) {
            throw BizException.forbidden("仅招聘者可操作");
        }
        return recruiter;
    }

    private String generateCode() {
        StringBuilder sb = new StringBuilder("HR");
        for (int i = 0; i < 8; i++) {
            sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }
}
