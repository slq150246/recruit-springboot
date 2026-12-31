/*
 * 文件说明：企业认证到期提醒：到期前和过期后发送站内通知并按周期去重。
 * 主要公开能力：remindExpiring。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.CompanyVerificationReminderMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class CompanyVerificationReminderService {

    private final CompanyMapper companyMapper;
    private final CompanyVerificationReminderMapper reminderMapper;
    private final NotificationService notificationService;

    public CompanyVerificationReminderService(CompanyMapper companyMapper,
                                              CompanyVerificationReminderMapper reminderMapper,
                                              NotificationService notificationService) {
        this.companyMapper = companyMapper;
        this.reminderMapper = reminderMapper;
        this.notificationService = notificationService;
    }

    // 方法说明：remindExpiring：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Scheduled(initialDelay = 8000, fixedDelay = 3600000)
    @Transactional
    public void remindExpiring() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime from = now.minusYears(1);
        LocalDateTime to = from.plusDays(30);
        List<Map<String, Object>> companies = companyMapper.listCompaniesForRenewalReminder(from, to);
        for (Map<String, Object> company : companies) {
            Long companyId = asLong(company.get("companyId"));
            LocalDateTime verifiedAt = asDateTime(company.get("verifiedAt"));
            LocalDateTime expiresAt = asDateTime(company.get("expiresAt"));
            if (companyId == null || verifiedAt == null || expiresAt == null) {
                continue;
            }
            int inserted = reminderMapper.insertReminderIgnore(companyId, "EXPIRING_30D", verifiedAt);
            if (inserted == 0) {
                continue;
            }
            List<Long> recipients = companyMapper.listRecruiterUserIdsByCompany(companyId);
            if (recipients == null || recipients.isEmpty()) {
                continue;
            }
            notificationService.notifyAll(recipients, "VERIFICATION", "企业认证即将到期",
                    "企业「" + company.get("name") + "」认证将于 "
                            + expiresAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
                            + " 到期，请及时重新提交认证材料；过期后岗位推荐优先级会降低，并向求职者显示“认证已过期”。",
                    "/recruiter/company");
            log.info("Sent 30-day verification reminder, companyId={}, expiresAt={}", companyId, expiresAt);
        }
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

    private LocalDateTime asDateTime(Object value) {
        if (value instanceof LocalDateTime time) {
            return time;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value != null) {
            try {
                return LocalDateTime.parse(value.toString());
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }
}
