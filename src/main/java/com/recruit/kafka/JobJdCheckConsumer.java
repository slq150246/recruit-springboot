/*
 * 文件说明：Kafka JD 审核消费者：按 checkId 执行岗位检查，异常抛出以便重试。
 * 主要公开能力：onMessage。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.service.JobJdCheckService;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class JobJdCheckConsumer {

    private final JobJdCheckService jobJdCheckService;
    private final ObjectMapper objectMapper;

    public JobJdCheckConsumer(JobJdCheckService jobJdCheckService, ObjectMapper objectMapper) {
        this.jobJdCheckService = jobJdCheckService;
        this.objectMapper = objectMapper;
    }

    // 方法说明：onMessage：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @KafkaListener(topics = "${app.kafka.jd-check-topic}", groupId = "recruit-ai")
    public void onMessage(ConsumerRecord<String, String> record) {
        try {
            JsonNode node = objectMapper.readTree(record.value());
            long checkId = node.path("checkId").asLong(0);
            if (checkId > 0) {
                jobJdCheckService.process(checkId);
                log.debug("JD check processed {}", checkId);
            }
        } catch (Exception e) {
            log.error("JD check consumer failed, value={}", record.value(), e);
            throw new RuntimeException(e);
        }
    }
}
