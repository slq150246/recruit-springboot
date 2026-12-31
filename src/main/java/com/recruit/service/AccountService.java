/*
 * 文件说明：账号安全服务：修改密码、注销校验、个人数据导出和删除。
 * 主要公开能力：sendPublicSmsCode、sendAccountSmsCode、changePassword、resetPassword、deleteAccount。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import com.recruit.common.PasswordPolicy;
import com.recruit.domain.UserAccount;
import com.recruit.dto.Dtos;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class AccountService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final SmsCodeService smsCodeService;
    private final LoginAttemptService loginAttemptService;
    private final AccountComplianceService accountComplianceService;
    private final AuditService auditService;

    public AccountService(UserMapper userMapper, PasswordEncoder passwordEncoder, SmsCodeService smsCodeService,
                          LoginAttemptService loginAttemptService,
                          AccountComplianceService accountComplianceService, AuditService auditService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.smsCodeService = smsCodeService;
        this.loginAttemptService = loginAttemptService;
        this.accountComplianceService = accountComplianceService;
        this.auditService = auditService;
    }

    // 方法说明：sendPublicSmsCode：创建或提交对应业务数据；参数校验和副作用见方法实现。
    public Map<String, Object> sendPublicSmsCode(Dtos.SmsCodeRequest req) {
        if (req == null) {
            throw BizException.badRequest("请求内容为空");
        }
        String purpose = req.purpose() == null ? "REGISTER" : req.purpose().trim().toUpperCase();
        if ("DELETE_ACCOUNT".equals(purpose)) {
            throw BizException.forbidden("注销账号验证码需要登录后获取");
        }
        return smsCodeService.send(req.phone(), purpose);
    }

    // 方法说明：sendAccountSmsCode：创建或提交对应业务数据；参数校验和副作用见方法实现。
    public Map<String, Object> sendAccountSmsCode(AuthUser user, String purpose) {
        if (!"DELETE_ACCOUNT".equalsIgnoreCase(purpose)) {
            throw BizException.badRequest("当前仅支持注销账号验证码");
        }
        if (user == null || user.userId() == null) {
            throw BizException.unauthorized("未登录");
        }
        UserAccount account = userMapper.findUserById(user.userId());
        if (account == null) {
            throw BizException.notFound("账号不存在");
        }
        return smsCodeService.send(account.getPhone(), "DELETE_ACCOUNT");
    }

    // 方法说明：changePassword：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public void changePassword(AuthUser authUser, Dtos.PasswordChangeRequest req) {
        if (req == null || req.oldPassword() == null || req.newPassword() == null) {
            throw BizException.badRequest("请输入原密码和新密码");
        }
        UserAccount account = userMapper.findUserById(authUser.userId());
        if (account == null) {
            throw BizException.notFound("账号不存在");
        }
        if (!passwordEncoder.matches(req.oldPassword(), account.getPasswordHash())) {
            throw BizException.badRequest("原密码不正确");
        }
        PasswordPolicy.requireStrong(req.newPassword());
        if (req.oldPassword().equals(req.newPassword())) {
            throw BizException.badRequest("新密码不能与原密码相同");
        }
        userMapper.updatePassword(account.getId(), passwordEncoder.encode(req.newPassword()));
        invalidateTokens(account.getId());
        loginAttemptService.reset(account.getPhone());
        auditService.log(account.getId(), authUser.role(), "PASSWORD_CHANGE", "USER", account.getId(), Map.of());
    }

    // 方法说明：resetPassword：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public void resetPassword(Dtos.PasswordResetRequest req) {
        if (req == null || req.phone() == null || req.smsCode() == null || req.newPassword() == null) {
            throw BizException.badRequest("请填写手机号、验证码和新密码");
        }
        PasswordPolicy.requireStrong(req.newPassword());
        smsCodeService.verify(req.phone(), "RESET_PASSWORD", req.smsCode());
        UserAccount account = userMapper.findUserByPhone(req.phone());
        if (account == null) {
            throw BizException.badRequest("手机号或验证码错误");
        }
        userMapper.updatePassword(account.getId(), passwordEncoder.encode(req.newPassword()));
        invalidateTokens(account.getId());
        loginAttemptService.reset(account.getPhone());
        auditService.log(account.getId(), account.getUserType(), "PASSWORD_RESET", "USER", account.getId(), Map.of());
    }

    // 方法说明：deleteAccount：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @Transactional
    public void deleteAccount(AuthUser authUser, Dtos.AccountDeleteRequest req) {
        if (authUser == null || authUser.userId() == null) {
            throw BizException.unauthorized("未登录");
        }
        if (req == null || req.password() == null || req.smsCode() == null) {
            throw BizException.badRequest("请输入登录密码和短信验证码");
        }
        UserAccount account = userMapper.findUserById(authUser.userId());
        if (account == null) {
            throw BizException.notFound("账号不存在");
        }
        if (!passwordEncoder.matches(req.password(), account.getPasswordHash())) {
            throw BizException.badRequest("登录密码不正确");
        }
        smsCodeService.verify(account.getPhone(), "DELETE_ACCOUNT", req.smsCode());
        if ("CANDIDATE".equals(authUser.role())) {
            accountComplianceService.deleteCandidateAccount(authUser);
        } else if ("RECRUITER".equals(authUser.role())) {
            accountComplianceService.deleteRecruiterAccount(authUser);
        } else if ("ADMIN".equals(authUser.role()) || "AUDITOR".equals(authUser.role())) {
            accountComplianceService.deletePlatformAccount(authUser);
        } else {
            throw BizException.forbidden("当前账号类型不支持自助注销");
        }
    }

    private void invalidateTokens(Long userId) {
        userMapper.upsertTokenInvalidBefore(userId, System.currentTimeMillis());
    }
}
