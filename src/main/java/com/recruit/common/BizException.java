/*
 * 文件说明：业务异常：携带 HTTP 状态、业务错误码和用户可读消息。
 * 主要公开能力：badRequest、unauthorized、forbidden、notFound、conflict。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.common;

import lombok.Getter;

@Getter
public class BizException extends RuntimeException {
    private final int httpStatus;
    private final int code;

    public BizException(int httpStatus, int code, String message) {
        super(message);
        this.httpStatus = httpStatus;
        this.code = code;
    }

    public BizException(int httpStatus, String message) {
        super(message);
        this.httpStatus = httpStatus;
        this.code = httpStatus == 400 ? 40001
                : httpStatus == 401 ? 40101
                : httpStatus == 403 ? 40301
                : httpStatus == 404 ? 40401
                : httpStatus == 409 ? 40901
                : httpStatus == 429 ? 42901
                : 50001;
    }

    // 方法说明：badRequest：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static BizException badRequest(String message) {
        return new BizException(400, 40001, message);
    }

    // 方法说明：unauthorized：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static BizException unauthorized(String message) {
        return new BizException(401, 40101, message);
    }

    // 方法说明：forbidden：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static BizException forbidden(String message) {
        return new BizException(403, 40301, message);
    }

    // 方法说明：notFound：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static BizException notFound(String message) {
        return new BizException(404, 40401, message);
    }

    // 方法说明：conflict：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static BizException conflict(String message) {
        return new BizException(409, 40901, message);
    }
}
