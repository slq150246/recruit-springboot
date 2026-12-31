/*
 * 文件说明：面试提醒定时任务：确认后的面试在 24 小时和 1 小时前提醒，并通过记录去重。
 * 主要公开能力：sendReminders。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.mapper.InterviewReminderMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class InterviewReminderService {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("MM-dd HH:mm");
    private final InterviewReminderMapper reminderMapper;
    private final NotificationService notificationService;

    public InterviewReminderService(InterviewReminderMapper reminderMapper, NotificationService notificationService) {
        this.reminderMapper = reminderMapper;
        this.notificationService = notificationService;
    }

    // 方法说明：sendReminders：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @Scheduled(initialDelay = 10000, fixedDelay = 60000)
    public void sendReminders() {
        try {
            LocalDateTime now = LocalDateTime.now();
            sendRange("24H", now.plusHours(1), now.plusHours(24));
            sendRange("1H", now, now.plusHours(1));
        } catch (Exception e) {
            log.warn("Interview reminder scan failed: {}", e.getMessage());
        }
    }

    private void sendRange(String reminderType, LocalDateTime from, LocalDateTime to) {
        List<Map<String, Object>> interviews = reminderMapper.findDue(from, to, reminderType);
        for (Map<String, Object> row : interviews) {
            try {
                Object idValue = row.get("interviewId");
                LocalDateTime scheduledAt = asDateTime(row.get("scheduledAt"));
                if (!(idValue instanceof Number interviewId) || scheduledAt == null) {
                    continue;
                }
                int inserted = reminderMapper.insertIgnore(interviewId.longValue(), reminderType, scheduledAt);
                if (inserted == 0) {
                    continue;
                }
                String jobTitle = String.valueOf(row.getOrDefault("jobTitle", "岗位"));
                String time = FORMATTER.format(scheduledAt);
                String title = "24H".equals(reminderType) ? "面试提醒：24 小时内开始" : "面试提醒：1 小时内开始";
                String content = "「" + jobTitle + "」面试将于 " + time + " 开始，请提前准备。";
                notifyUser(row.get("candidateUserId"), title, content);
                notifyUser(row.get("recruiterUserId"), title, content);
            } catch (Exception e) {
                log.warn("Interview reminder failed for interview {}: {}", row.get("interviewId"), e.getMessage());
            }
        }
    }

    private void notifyUser(Object userId, String title, String content) {
        if (userId instanceof Number n) {
            notificationService.notify(n.longValue(), "INTERVIEW_REMINDER", title, content, "/interviews");
        }
    }

    private LocalDateTime asDateTime(Object value) {
        if (value instanceof LocalDateTime time) {
            return time;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.util.Date date) {
            return new java.sql.Timestamp(date.getTime()).toLocalDateTime();
        }
        if (value != null) {
            try {
                return LocalDateTime.parse(String.valueOf(value).replace(' ', 'T'));
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }
}
