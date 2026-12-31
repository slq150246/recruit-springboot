/*
 * 文件说明：Kafka Topic 配置：岗位同步、举报初审、JD 审核和死信 topic。
 * 主要公开能力：jobSyncTopic、reportTriageTopic、jdCheckTopic、deadLetterTopic。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    // 方法说明：jobSyncTopic：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Bean
    public NewTopic jobSyncTopic(@Value("${app.kafka.job-sync-topic}") String name) {
        return TopicBuilder.name(name).partitions(1).replicas(1).build();
    }

    // 方法说明：reportTriageTopic：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Bean
    public NewTopic reportTriageTopic(@Value("${app.kafka.report-triage-topic}") String name) {
        return TopicBuilder.name(name).partitions(1).replicas(1).build();
    }

    // 方法说明：jdCheckTopic：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Bean
    public NewTopic jdCheckTopic(@Value("${app.kafka.jd-check-topic}") String name) {
        return TopicBuilder.name(name).partitions(1).replicas(1).build();
    }

    // 方法说明：deadLetterTopic：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Bean
    public NewTopic deadLetterTopic(@Value("${app.kafka.dead-letter-topic}") String name) {
        return TopicBuilder.name(name).partitions(1).replicas(1).build();
    }
}
