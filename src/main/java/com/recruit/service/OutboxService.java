/*
 * 文件说明：Outbox 事件写入：把岗位同步、举报初审和 JD 审核事件落库，保证异步最终一致性。
 * 主要公开能力：jobSync、reportTriage、jdCheck。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.domain.OutboxEvent;
import com.recruit.mapper.OutboxMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;

@Slf4j
@Service
public class OutboxService {

    private final OutboxMapper outboxMapper;
    private final ObjectMapper objectMapper;

    public OutboxService(OutboxMapper outboxMapper, ObjectMapper objectMapper) {
        this.outboxMapper = outboxMapper;
        this.objectMapper = objectMapper;
    }

    // 方法说明：jobSync：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void jobSync(Long jobId) {
        publish("JOB", jobId, "JOB_SYNC", Map.of("id", jobId));
    }

    // 方法说明：reportTriage：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void reportTriage(Long reportId) {
        publish("REPORT", reportId, "REPORT_TRIAGE", Map.of("id", reportId));
    }

    // 方法说明：jdCheck：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void jdCheck(Long checkId, Long jobId) {
        publish("JOB_JD_CHECK", checkId, "JD_CHECK", Map.of("checkId", checkId, "jobId", jobId));
    }

    private void publish(String aggregateType, Long aggregateId, String eventType, Map<String, Object> payload) {
        try {
            OutboxEvent event = new OutboxEvent();
            event.setAggregateType(aggregateType);
            event.setAggregateId(aggregateId);
            event.setEventType(eventType);
            event.setPayload(objectMapper.writeValueAsString(payload));
            event.setStatus("PENDING");
            outboxMapper.insertOutbox(event);
        } catch (Exception e) {
            log.error("Failed to create outbox event {} for {}", eventType, aggregateId, e);
            throw new RuntimeException(e);
        }
    }
}
