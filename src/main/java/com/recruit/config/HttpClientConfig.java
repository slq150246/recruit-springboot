/*
 * 文件说明：HTTP 客户端配置：定义 AI 与 Elasticsearch 使用的 RestClient。
 * 主要公开能力：esRestClient、aiRestClient。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class HttpClientConfig {

    // 方法说明：esRestClient：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Bean("esRestClient")
    public RestClient esRestClient(@Value("${app.es.base-url}") String baseUrl,
                                   @Value("${app.es.username:}") String username,
                                   @Value("${app.es.password:}") String password) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(15000);
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(stripTrailingSlash(baseUrl))
                .requestFactory(factory);
        if (username != null && !username.isBlank()) {
            builder.defaultHeaders(headers -> headers.setBasicAuth(username, password == null ? "" : password));
        }
        return builder.build();
    }

    // 方法说明：aiRestClient：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Bean("aiRestClient")
    public RestClient aiRestClient(@Value("${app.ai.base-url}") String baseUrl,
                                   @Value("${app.ai.timeout-seconds:180}") int timeoutSeconds) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(timeoutSeconds * 1000);
        return RestClient.builder()
                .baseUrl(stripTrailingSlash(baseUrl))
                .requestFactory(factory)
                .build();
    }

    private String stripTrailingSlash(String value) {
        if (value == null) {
            return "";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
