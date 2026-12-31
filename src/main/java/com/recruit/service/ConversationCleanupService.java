/*
 * 文件说明：会话清理定时任务：按保留天数分批删除长期无沟通会话和消息，不删除投递和面试。
 * 主要公开能力：cleanupScheduled、cleanup。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.mapper.ConversationMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deletes chat conversations (and their messages) that have had no activity for
 * the configured retention period. Applications, interviews and notifications
 * are intentionally not part of this cleanup.
 */
@Slf4j
@Service
public class ConversationCleanupService {

    private final ConversationMapper conversationMapper;

    @Value("${app.messages.retention-days:30}")
    private int retentionDays;

    @Value("${app.messages.cleanup-batch-size:500}")
    private int batchSize;

    public ConversationCleanupService(ConversationMapper conversationMapper) {
        this.conversationMapper = conversationMapper;
    }

    @Scheduled(initialDelayString = "${app.messages.cleanup-initial-delay-ms:120000}",
            fixedDelayString = "${app.messages.cleanup-interval-ms:21600000}")
    // 方法说明：cleanupScheduled：删除、撤销或清理对应数据；注意关联数据和权限约束。
    public void cleanupScheduled() {
        try {
            Map<String, Object> result = cleanup();
            if (((Number) result.getOrDefault("conversations", 0)).longValue() > 0) {
                log.info("Conversation cleanup completed: {}", result);
            }
        } catch (Exception e) {
            log.warn("Conversation cleanup failed: {}", e.getMessage());
        }
    }

    // 方法说明：cleanup：删除、撤销或清理对应数据；注意关联数据和权限约束。
    public Map<String, Object> cleanup() {
        int safeDays = Math.max(1, retentionDays);
        int safeBatch = Math.max(1, Math.min(batchSize, 2000));
        LocalDateTime cutoff = LocalDateTime.now().minusDays(safeDays);
        long conversations = 0;
        long messages = 0;
        while (true) {
            List<Long> ids = conversationMapper.listStaleConversationIds(cutoff, safeBatch);
            if (ids == null || ids.isEmpty()) {
                break;
            }
            messages += conversationMapper.deleteMessagesByConversationIds(ids);
            int deleted = conversationMapper.deleteConversationsByIds(ids);
            conversations += deleted;
            if (deleted <= 0 || ids.size() < safeBatch) {
                break;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("retentionDays", safeDays);
        result.put("cutoff", cutoff);
        result.put("conversations", conversations);
        result.put("messages", messages);
        return result;
    }
}
