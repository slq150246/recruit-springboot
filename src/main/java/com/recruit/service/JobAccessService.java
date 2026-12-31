/*
 * 文件说明：岗位访问权限服务：企业管理员、岗位负责人、协同人和普通 HR 的查看与操作范围判断。
 * 主要公开能力：canView、canEdit、requireEdit、canAccess、requireAccess、collaboratorJobIds、visibleJobIds。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import com.recruit.domain.Job;
import com.recruit.domain.RecruiterProfile;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.JobCollaboratorMapper;
import com.recruit.mapper.JobMapper;
import com.recruit.security.AuthUser;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Service
public class JobAccessService {

    private final JobCollaboratorMapper collaboratorMapper;
    private final CompanyMapper companyMapper;
    private final JobMapper jobMapper;

    public JobAccessService(JobCollaboratorMapper collaboratorMapper, CompanyMapper companyMapper,
                            JobMapper jobMapper) {
        this.collaboratorMapper = collaboratorMapper;
        this.companyMapper = companyMapper;
        this.jobMapper = jobMapper;
    }

    // 方法说明：canView：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public boolean canView(Job job, RecruiterProfile recruiter) {
        return job != null && recruiter != null && job.getCompanyId().equals(recruiter.getCompanyId());
    }

    // 方法说明：canEdit：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public boolean canEdit(Job job, RecruiterProfile recruiter) {
        if (!canView(job, recruiter)) {
            return false;
        }
        return Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())
                || job.getRecruiterId() != null && job.getRecruiterId().equals(recruiter.getId());
    }

    // 方法说明：requireEdit：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public void requireEdit(Job job, RecruiterProfile recruiter) {
        if (!canEdit(job, recruiter)) {
            throw BizException.forbidden("只有岗位负责人或企业管理员可以修改该岗位");
        }
    }

    // 方法说明：canAccess：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public boolean canAccess(Job job, RecruiterProfile recruiter) {
        if (!canView(job, recruiter)) {
            return false;
        }
        if (Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())
                || job.getRecruiterId() != null && job.getRecruiterId().equals(recruiter.getId())) {
            return true;
        }
        return collaboratorMapper.isCollaborator(job.getId(), recruiter.getId());
    }

    // 方法说明：requireAccess：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public void requireAccess(Job job, RecruiterProfile recruiter) {
        if (!canAccess(job, recruiter)) {
            throw BizException.forbidden("无权操作该岗位");
        }
    }

    // 方法说明：requireAccess：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public RecruiterProfile requireAccess(AuthUser user, Job job) {
        if (user == null || user.recruiterId() == null) {
            throw BizException.forbidden("仅招聘者可操作");
        }
        RecruiterProfile recruiter = companyMapper.findRecruiterById(user.recruiterId());
        if (!canAccess(job, recruiter)) {
            throw BizException.forbidden("无权操作该岗位");
        }
        return recruiter;
    }

    // 方法说明：collaboratorJobIds：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Set<Long> collaboratorJobIds(RecruiterProfile recruiter) {
        if (recruiter == null || Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())) {
            return Set.of();
        }
        return new HashSet<>(collaboratorMapper.listJobIdsByRecruiter(recruiter.getId()));
    }

    // 方法说明：visibleJobIds：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Set<Long> visibleJobIds(RecruiterProfile recruiter) {
        if (recruiter == null) {
            return Set.of();
        }
        if (Boolean.TRUE.equals(recruiter.getIsCompanyAdmin())) {
            return jobMapper.listCardsByCompany(recruiter.getCompanyId()).stream()
                    .map(card -> card.get("jobId")).filter(java.util.Objects::nonNull)
                    .map(value -> ((Number) value).longValue())
                    .collect(java.util.stream.Collectors.toSet());
        }
        Set<Long> collaborations = collaboratorJobIds(recruiter);
        Set<Long> result = new HashSet<>();
        for (Map<String, Object> card : jobMapper.listCardsByCompany(recruiter.getCompanyId())) {
            Object jobIdValue = card.get("jobId");
            if (!(jobIdValue instanceof Number number)) {
                continue;
            }
            long jobId = number.longValue();
            Object owner = card.get("recruiterId");
            boolean ownerMatch = owner instanceof Number ownerNumber
                    && recruiter.getId() != null && recruiter.getId().longValue() == ownerNumber.longValue();
            if (ownerMatch || collaborations.contains(jobId)) {
                result.add(jobId);
            }
        }
        return result;
    }
}
