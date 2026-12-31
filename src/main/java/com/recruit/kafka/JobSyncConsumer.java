/*
 * 文件说明：Kafka 岗位同步消费者：按岗位 ID 增量更新 Elasticsearch 索引。
 * 主要公开能力：onMessage。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.service.SearchIndexService;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class JobSyncConsumer {

    private final SearchIndexService searchIndexService;
    private final ObjectMapper objectMapper;

    public JobSyncConsumer(SearchIndexService searchIndexService, ObjectMapper objectMapper) {
        this.searchIndexService = searchIndexService;
        this.objectMapper = objectMapper;
    }

    // 方法说明：onMessage：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @KafkaListener(topics = "${app.kafka.job-sync-topic}", groupId = "recruit-search")
    public void onMessage(ConsumerRecord<String, String> record) {
        try {
            JsonNode node = objectMapper.readTree(record.value());
            long jobId = node.path("id").asLong(0);
            if (jobId > 0) {
                searchIndexService.indexJob(jobId);
                log.debug("Indexed job {} from Kafka", jobId);
            }
        } catch (Exception e) {
            log.warn("Job sync consumer failed, value={}: {}", record.value(), e.getMessage());
        }
    }
}
