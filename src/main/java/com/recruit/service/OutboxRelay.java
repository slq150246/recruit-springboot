/*
 * 文件说明：Outbox 定时中继：扫描 PENDING 事件并投递 Kafka，失败后等待下次重试。
 * 主要公开能力：relay。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.domain.OutboxEvent;
import com.recruit.mapper.OutboxMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class OutboxRelay {

    private final OutboxMapper outboxMapper;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String jobSyncTopic;
    private final String reportTriageTopic;
    private final String jdCheckTopic;

    public OutboxRelay(OutboxMapper outboxMapper, KafkaTemplate<String, String> kafkaTemplate,
                       @Value("${app.kafka.job-sync-topic}") String jobSyncTopic,
                       @Value("${app.kafka.report-triage-topic}") String reportTriageTopic,
                       @Value("${app.kafka.jd-check-topic}") String jdCheckTopic) {
        this.outboxMapper = outboxMapper;
        this.kafkaTemplate = kafkaTemplate;
        this.jobSyncTopic = jobSyncTopic;
        this.reportTriageTopic = reportTriageTopic;
        this.jdCheckTopic = jdCheckTopic;
    }

    // 方法说明：relay：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Scheduled(initialDelay = 5000, fixedDelay = 2000)
    public void relay() {
        List<OutboxEvent> events;
        try {
            events = outboxMapper.selectPending(50);
        } catch (Exception e) {
            log.warn("Outbox poll failed: {}", e.getMessage());
            return;
        }
        for (OutboxEvent event : events) {
            try {
                String topic = "JOB_SYNC".equals(event.getEventType()) ? jobSyncTopic
                        : "REPORT_TRIAGE".equals(event.getEventType()) ? reportTriageTopic
                        : "JD_CHECK".equals(event.getEventType()) ? jdCheckTopic : null;
                if (topic == null) {
                    outboxMapper.markFailed(event.getId(), "Unknown event type: " + event.getEventType());
                    continue;
                }
                String payload = event.getPayload() == null ? "{}" : event.getPayload();
                kafkaTemplate.send(topic, String.valueOf(event.getAggregateId()), payload)
                        .get(5, TimeUnit.SECONDS);
                outboxMapper.markPublished(event.getId());
            } catch (Exception e) {
                log.warn("Outbox publish failed, event={} type={}: {}", event.getId(), event.getEventType(), e.getMessage());
                try {
                    outboxMapper.markFailed(event.getId(), e.getClass().getSimpleName() + ": " + e.getMessage());
                } catch (Exception ignored) {
                    // next scheduled poll will retry reading PENDING rows
                }
            }
        }
    }
}
