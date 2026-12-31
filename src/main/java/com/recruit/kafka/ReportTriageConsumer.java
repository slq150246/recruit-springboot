/*
 * 文件说明：Kafka 举报初审消费者：执行 AI 初审，异常抛出以便重试。
 * 主要公开能力：onMessage。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.service.AiReportService;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ReportTriageConsumer {

    private final AiReportService aiReportService;
    private final ObjectMapper objectMapper;

    public ReportTriageConsumer(AiReportService aiReportService, ObjectMapper objectMapper) {
        this.aiReportService = aiReportService;
        this.objectMapper = objectMapper;
    }

    // 方法说明：onMessage：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @KafkaListener(topics = "${app.kafka.report-triage-topic}", groupId = "recruit-ai")
    public void onMessage(ConsumerRecord<String, String> record) {
        try {
            JsonNode node = objectMapper.readTree(record.value());
            long reportId = node.path("id").asLong(0);
            if (reportId > 0) {
                aiReportService.triage(reportId);
                log.debug("AI triage handled report {}", reportId);
            }
        } catch (Exception e) {
            log.error("Report triage consumer failed, value={}", record.value(), e);
            throw new RuntimeException(e);
        }
    }
}
