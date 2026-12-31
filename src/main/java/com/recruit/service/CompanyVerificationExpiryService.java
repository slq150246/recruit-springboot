/*
 * 文件说明：企业认证有效期定时检查：到期认证自动转为 EXPIRED。
 * 主要公开能力：expireCompanies、expireNow。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.JobMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
public class CompanyVerificationExpiryService {

    private final CompanyMapper companyMapper;
    private final JobMapper jobMapper;
    private final OutboxService outboxService;
    private final NotificationService notificationService;

    public CompanyVerificationExpiryService(CompanyMapper companyMapper, JobMapper jobMapper,
                                            OutboxService outboxService, NotificationService notificationService) {
        this.companyMapper = companyMapper;
        this.jobMapper = jobMapper;
        this.outboxService = outboxService;
        this.notificationService = notificationService;
    }

    // 方法说明：expireCompanies：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @Scheduled(initialDelay = 5000, fixedDelay = 600000)
    @Transactional
    public void expireCompanies() {
        expireNow();
    }

    // 方法说明：expireNow：删除、撤销或清理对应数据；注意关联数据和权限约束。
    public int expireNow() {
        LocalDateTime cutoff = LocalDateTime.now().minusYears(1);
        List<Long> companyIds = companyMapper.findExpiredVerifiedCompanyIds(cutoff);
        if (companyIds == null || companyIds.isEmpty()) {
            return 0;
        }
        int updated = companyMapper.markExpired(cutoff);
        for (Long companyId : companyIds) {
            for (Long jobId : jobMapper.listJobIdsByCompany(companyId)) {
                outboxService.jobSync(jobId);
            }
            notificationService.notifyAll(companyMapper.listRecruiterUserIdsByCompany(companyId),
                    "VERIFICATION", "企业认证已过期",
                    "企业认证已过期，请重新提交认证材料。认证过期期间岗位会降低推荐优先级，并向求职者显示“认证已过期”。",
                    "/recruiter/company");
            log.info("Company verification expired: companyId={}", companyId);
        }
        return updated;
    }
}
