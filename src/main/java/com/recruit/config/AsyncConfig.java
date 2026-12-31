/*
 * 文件说明：异步线程池配置：为岗位 JD 审核提供单线程、有限队列的执行器。
 * 主要公开能力：jdCheckExecutor。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
public class AsyncConfig {

    // 方法说明：jdCheckExecutor：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Bean(name = "jdCheckExecutor")
    public Executor jdCheckExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("jd-check-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
        return executor;
    }
}
