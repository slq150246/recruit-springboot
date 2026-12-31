/*
 * 文件说明：账号安全接口：短信验证码、修改密码、账号注销和个人数据导出。
 * 主要公开能力：smsCode、changePassword、deleteAccount、export。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.controller;

import com.recruit.common.ApiResponse;
import com.recruit.dto.Dtos;
import com.recruit.security.SecurityUtils;
import com.recruit.service.AccountComplianceService;
import com.recruit.service.AccountService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/account")
public class AccountController {

    private final AccountService accountService;
    private final AccountComplianceService accountComplianceService;

    public AccountController(AccountService accountService, AccountComplianceService accountComplianceService) {
        this.accountService = accountService;
        this.accountComplianceService = accountComplianceService;
    }

    // 方法说明：smsCode：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/sms-code")
    public ApiResponse<Map<String, Object>> smsCode(@RequestBody(required = false) Dtos.SmsCodeRequest req) {
        return ApiResponse.ok(accountService.sendAccountSmsCode(SecurityUtils.current(),
                req == null ? null : req.purpose()));
    }

    // 方法说明：changePassword：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PutMapping("/password")
    public ApiResponse<Map<String, Object>> changePassword(@RequestBody Dtos.PasswordChangeRequest req) {
        accountService.changePassword(SecurityUtils.current(), req);
        return ApiResponse.ok(Map.of("changed", true));
    }

    // 方法说明：deleteAccount：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @PostMapping("/delete")
    public ApiResponse<Map<String, Object>> deleteAccount(@RequestBody Dtos.AccountDeleteRequest req) {
        accountService.deleteAccount(SecurityUtils.current(), req);
        return ApiResponse.ok(Map.of("deleted", true));
    }

    // 方法说明：export：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/export")
    public ApiResponse<Map<String, Object>> export() {
        return ApiResponse.ok(accountComplianceService.exportCandidate(SecurityUtils.current()));
    }
}
