/*
 * 文件说明：统一 API 响应结构：code、message、data。
 * 主要公开能力：ok、fail。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.common;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponse<T> {
    private int code;
    private String message;
    private T data;

    // 方法说明：ok：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "success", data);
    }

    // 方法说明：ok：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(0, "success", null);
    }

    // 方法说明：fail：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static <T> ApiResponse<T> fail(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }
}
