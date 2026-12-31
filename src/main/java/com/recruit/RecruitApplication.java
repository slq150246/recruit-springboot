/*
 * 文件说明：Spring Boot 应用启动入口。
 * 主要公开能力：main。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@SpringBootApplication
@EnableScheduling
@EnableKafka
@MapperScan("com.recruit.mapper")
public class RecruitApplication {

    // 方法说明：main：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
        SpringApplication.run(RecruitApplication.class, args);
    }
}
