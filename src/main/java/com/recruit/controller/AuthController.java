/*
 * 文件说明：认证接口：注册、登录、短信验证码、重置密码和当前用户信息。
 * 主要公开能力：register、login、smsCode、resetPassword、me。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.controller;

import com.recruit.common.ApiResponse;
import com.recruit.dto.Dtos;
import com.recruit.security.SecurityUtils;
import com.recruit.service.AccountService;
import com.recruit.service.AuthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AccountService accountService;

    public AuthController(AuthService authService, AccountService accountService) {
        this.authService = authService;
        this.accountService = accountService;
    }

    // 方法说明：注册：校验参数、短信和公司/HR 模式后写入账号与档案。
    @PostMapping("/register")
    public ApiResponse<Map<String, Object>> register(@RequestBody Dtos.RegisterRequest req) {
        return ApiResponse.ok(authService.register(req));
    }

    // 方法说明：登录：校验账号状态、密码和失败限制，签发 JWT。
    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@RequestBody Dtos.LoginRequest req) {
        return ApiResponse.ok(authService.login(req));
    }

    // 方法说明：smsCode：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/sms-code")
    public ApiResponse<Map<String, Object>> smsCode(@RequestBody Dtos.SmsCodeRequest req) {
        return ApiResponse.ok(accountService.sendPublicSmsCode(req));
    }

    // 方法说明：resetPassword：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/password/reset")
    public ApiResponse<Map<String, Object>> resetPassword(@RequestBody Dtos.PasswordResetRequest req) {
        accountService.resetPassword(req);
        return ApiResponse.ok(Map.of("reset", true));
    }

    // 方法说明：me：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me() {
        return ApiResponse.ok(authService.me(SecurityUtils.current()));
    }
}
