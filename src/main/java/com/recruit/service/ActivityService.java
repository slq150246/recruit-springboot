/*
 * 文件说明：岗位活跃度服务：按有效操作、回复率、未处理投递和到期日计算 ACTIVE/LOW/DORMANT，并驱动生命周期定时任务。
 * 主要公开能力：recalculate、effectiveAction、lifecycleSweep。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.domain.Job;
import com.recruit.mapper.ApplicationMapper;
import com.recruit.mapper.JobMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
public class ActivityService {

    private final JobMapper jobMapper;
    private final ApplicationMapper applicationMapper;
    private final OutboxService outboxService;

    public ActivityService(JobMapper jobMapper, ApplicationMapper applicationMapper, OutboxService outboxService) {
        this.jobMapper = jobMapper;
        this.applicationMapper = applicationMapper;
        this.outboxService = outboxService;
    }

    /**
     * Recompute the activity level and 30-day application statistics for one job.
     * This mirrors docs/01: active <=7d; low 7-30d or reply rate <20%; dormant >30d,
     * unhandled application older than 14d, or reply rate <10%.
     */
    public void recalculate(Long jobId) {
        Job job = jobMapper.findJobById(jobId);
        if (job == null || !"PUBLISHED".equals(job.getLifecycleStatus())) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> stats = applicationMapper.statsByJob(jobId, now.minusDays(30));
        int applications = asInt(stats == null ? null : stats.get("applications30d"));
        int handled = asInt(stats == null ? null : stats.get("handledApplications"));
        int interviews = asInt(stats == null ? null : stats.get("interviews"));
        LocalDateTime oldest = asDateTime(stats == null ? null : stats.get("oldestUnhandled"));
        BigDecimal replyRate = applications == 0 ? null
                : BigDecimal.valueOf(handled * 100.0 / applications).setScale(2, RoundingMode.HALF_UP);

        LocalDateTime lastAction = job.getLastEffectiveActionAt();
        if (lastAction == null) {
            lastAction = job.getPublishedAt() != null ? job.getPublishedAt() : job.getCreatedAt();
        }
        long daysSinceAction = lastAction == null ? 0 : Duration.between(lastAction, now).toDays();
        long oldestDays = oldest == null ? 0 : Duration.between(oldest, now).toDays();
        double rate = replyRate == null ? 0 : replyRate.doubleValue();

        String activity;
        if (daysSinceAction > 30 || oldestDays > 14 || (applications >= 3 && rate < 10)) {
            activity = "DORMANT";
        } else if (daysSinceAction > 7 || (applications >= 3 && rate < 20)) {
            activity = "LOW";
        } else {
            activity = "ACTIVE";
        }

        boolean changed = !Objects.equals(job.getApplications30d(), applications)
                || !Objects.equals(job.getHandledApplications30d(), handled)
                || !Objects.equals(job.getInterviews30d(), interviews)
                || !Objects.equals(job.getActivityLevel(), activity)
                || !Objects.equals(job.getOldestUnhandledApplicationAt(), oldest)
                || (replyRate == null ? job.getReplyRate30d() != null
                    : job.getReplyRate30d() == null || replyRate.compareTo(job.getReplyRate30d()) != 0);
        if (!changed) {
            return;
        }

        Job update = new Job();
        update.setId(jobId);
        update.setApplications30d(applications);
        update.setHandledApplications30d(handled);
        update.setInterviews30d(interviews);
        update.setReplyRate30d(replyRate);
        update.setOldestUnhandledApplicationAt(oldest);
        update.setActivityLevel(activity);
        jobMapper.updateActivity(update);
        outboxService.jobSync(jobId);
    }

    // 方法说明：effectiveAction：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void effectiveAction(Long jobId) {
        jobMapper.updateLastEffectiveAction(jobId, LocalDateTime.now());
        recalculate(jobId);
    }

    // 方法说明：lifecycleSweep：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Scheduled(initialDelay = 30000, fixedDelay = 60000)
    public void lifecycleSweep() {
        List<Job> jobs = jobMapper.listPublishedJobs();
        LocalDateTime now = LocalDateTime.now();
        for (Job job : jobs) {
            try {
                if (job.getExpiresAt() != null && !now.isBefore(job.getExpiresAt())) {
                    jobMapper.updateLifecycle(job.getId(), "EXPIRED", null);
                    outboxService.jobSync(job.getId());
                } else {
                    recalculate(job.getId());
                }
            } catch (Exception e) {
                log.warn("Lifecycle sweep failed for job {}: {}", job.getId(), e.getMessage());
            }
        }
    }

    private int asInt(Object value) {
        if (value instanceof Number n) {
            return n.intValue();
        }
        return value == null ? 0 : Integer.parseInt(value.toString());
    }

    private LocalDateTime asDateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime time) {
            return time;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        String text = value.toString();
        try {
            return LocalDateTime.parse(text);
        } catch (Exception ignored) {
            return Timestamp.valueOf(text).toLocalDateTime();
        }
    }
}
