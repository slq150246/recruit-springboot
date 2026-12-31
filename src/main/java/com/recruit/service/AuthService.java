/*
 * 文件说明：认证业务：注册分流、密码与登录失败校验、JWT 签发、短信验证和账号状态检查。
 * 主要公开能力：register、login、me。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import com.recruit.common.PasswordPolicy;
import com.recruit.domain.CandidatePreference;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.Company;
import com.recruit.domain.CompanyInvite;
import com.recruit.domain.RecruiterProfile;
import com.recruit.domain.UserAccount;
import com.recruit.dto.Dtos;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import com.recruit.security.JwtService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
public class AuthService {

    private final UserMapper userMapper;
    private final CompanyMapper companyMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginAttemptService loginAttemptService;
    private final CompanyTeamService companyTeamService;
    private final SmsCodeService smsCodeService;
    private final PlatformPermissionService platformPermissionService;
    @Value("${app.legal.version:2026-12}")
    private String legalVersion;

    public AuthService(UserMapper userMapper, CompanyMapper companyMapper,
                       PasswordEncoder passwordEncoder, JwtService jwtService,
                       LoginAttemptService loginAttemptService, CompanyTeamService companyTeamService,
                       SmsCodeService smsCodeService, PlatformPermissionService platformPermissionService) {
        this.userMapper = userMapper;
        this.companyMapper = companyMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginAttemptService = loginAttemptService;
        this.companyTeamService = companyTeamService;
        this.smsCodeService = smsCodeService;
        this.platformPermissionService = platformPermissionService;
    }

    // 方法说明：注册：校验参数、短信和公司/HR 模式后写入账号与档案。
    @Transactional
    public Map<String, Object> register(Dtos.RegisterRequest req) {
        if (req == null || req.phone() == null || !req.phone().matches("^1\\d{10}$")) {
            throw BizException.badRequest("请输入正确的 11 位手机号");
        }
        PasswordPolicy.requireStrong(req.password());
        if (!Boolean.TRUE.equals(req.agreed())) {
            throw BizException.badRequest("请先阅读并同意用户协议和隐私政策");
        }
        String userType = req.userType() == null ? "CANDIDATE" : req.userType().trim().toUpperCase();
        if (!"CANDIDATE".equals(userType) && !"RECRUITER".equals(userType)) {
            throw BizException.badRequest("不支持的注册类型");
        }
        if (userMapper.findUserByPhone(req.phone()) != null) {
            throw BizException.conflict("手机号已注册");
        }
        String companyMode = req.companyMode() == null ? "" : req.companyMode().trim().toUpperCase();
        boolean joiningCompany = "RECRUITER".equals(userType) && "HR".equals(companyMode);
        if ("RECRUITER".equals(userType) && !"ADMIN".equals(companyMode) && !"HR".equals(companyMode)) {
            throw BizException.badRequest("招聘者注册请选择创建公司或加入公司");
        }
        if (joiningCompany && (req.inviteCode() == null || req.inviteCode().isBlank())) {
            throw BizException.badRequest("招聘 HR 加入公司需要填写公司邀请码");
        }
        if ("RECRUITER".equals(userType) && !joiningCompany
                && (req.companyName() == null || req.companyName().isBlank())) {
            throw BizException.badRequest("企业管理员注册需要填写公司名称");
        }
        String nickname = req.nickname() == null || req.nickname().isBlank()
                ? (userType.equals("CANDIDATE") ? "求职者" : "招聘者") : req.nickname().trim();
        if (nickname.length() > 50) {
            throw BizException.badRequest("昵称最多 50 个字符");
        }
        if (req.companyName() != null && req.companyName().trim().length() > 200) {
            throw BizException.badRequest("公司名称最多 200 个字符");
        }
        smsCodeService.verify(req.phone(), "REGISTER", req.smsCode());
        try {
            UserAccount user = new UserAccount();
            user.setPhone(req.phone());
            user.setPasswordHash(passwordEncoder.encode(req.password()));
            user.setNickname(nickname);
            user.setUserType(userType);
            user.setStatus(joiningCompany ? "PENDING" : "ACTIVE");
            userMapper.insertUser(user);
            userMapper.insertUserConsent(user.getId(), legalVersion, legalVersion);

            if ("CANDIDATE".equals(userType)) {
                CandidateProfile profile = new CandidateProfile();
                profile.setUserId(user.getId());
                profile.setRealName(nickname);
                profile.setResumeVisibility("PRIVATE");
                profile.setConsentAiAt(LocalDateTime.now());
                profile.setCompleteness(0);
                profile.setLastActiveAt(LocalDateTime.now());
                userMapper.insertCandidateProfile(profile);

                CandidatePreference preference = new CandidatePreference();
                preference.setCandidateId(profile.getId());
                preference.setAcceptOutsourcing(true);
                preference.setAcceptDispatch(true);
                preference.setAcceptHeadhunter(true);
                userMapper.insertPreference(preference);
            } else {
                Company company;
                CompanyInvite invite = null;
                if (joiningCompany) {
                    invite = companyTeamService.validateInvite(req.inviteCode());
                    company = companyMapper.findCompanyById(invite.getCompanyId());
                    if (company == null) {
                        throw BizException.conflict("邀请码对应企业不存在");
                    }
                } else {
                    company = new Company();
                    company.setName(req.companyName().trim());
                    company.setCompanyType("GENERAL");
                    company.setVerifiedStatus("UNVERIFIED");
                    company.setCreatedByUserId(user.getId());
                    companyMapper.insertCompany(company);
                }

                RecruiterProfile recruiter = new RecruiterProfile();
                recruiter.setUserId(user.getId());
                recruiter.setCompanyId(company.getId());
                recruiter.setRealName(nickname);
                recruiter.setIsCompanyAdmin(invite == null);
                recruiter.setStatus(invite == null ? "ACTIVE" : "PENDING");
                companyMapper.insertRecruiter(recruiter);
                if (invite != null) {
                    companyTeamService.markUsed(invite, user.getId());
                }
            }
            return buildUserView(user);
        } catch (DuplicateKeyException e) {
            throw BizException.conflict("手机号已注册");
        }
    }

    // 方法说明：登录：校验账号状态、密码和失败限制，签发 JWT。
    public Map<String, Object> login(Dtos.LoginRequest req) {
        if (req == null || req.phone() == null || req.password() == null) {
            throw BizException.badRequest("请输入手机号和密码");
        }
        loginAttemptService.assertNotLocked(req.phone());
        UserAccount user = userMapper.findUserByPhone(req.phone());
        if (user == null || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            loginAttemptService.recordFailure(req.phone());
            throw new BizException(401, 40101, "手机号或密码错误");
        }
        if ("PENDING".equals(user.getStatus())) {
            throw BizException.forbidden("招聘账号已加入企业，等待企业管理员激活后登录");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw BizException.forbidden("账号已停用");
        }
        loginAttemptService.reset(req.phone());
        userMapper.updateLastLogin(user.getId());

        Map<String, Object> view = buildUserView(user);
        AuthUser authUser = new AuthUser(user.getId(), user.getUserType(), null, null, null);
        if ("CANDIDATE".equals(user.getUserType())) {
            CandidateProfile profile = userMapper.findCandidateByUserId(user.getId());
            if (profile != null) {
                userMapper.updateCandidateLastActive(profile.getId());
                authUser = new AuthUser(user.getId(), user.getUserType(), profile.getId(), null, null);
            }
        } else if ("RECRUITER".equals(user.getUserType())) {
            RecruiterProfile recruiter = companyMapper.findRecruiterByUserId(user.getId());
            if (recruiter != null) {
                authUser = new AuthUser(user.getId(), user.getUserType(), null,
                        recruiter.getId(), recruiter.getCompanyId());
            }
        }
        view.put("token", jwtService.generate(authUser));
        return view;
    }

    // 方法说明：me：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> me(AuthUser authUser) {
        UserAccount user = userMapper.findUserById(authUser.userId());
        if (user == null) {
            throw BizException.unauthorized("用户不存在");
        }
        return buildUserView(user);
    }

    private Map<String, Object> buildUserView(UserAccount user) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", user.getId());
        view.put("phone", user.getPhone());
        view.put("nickname", user.getNickname());
        view.put("userType", user.getUserType());
        view.put("role", user.getUserType());
        view.put("status", user.getStatus());
        if ("CANDIDATE".equals(user.getUserType())) {
            CandidateProfile profile = userMapper.findCandidateByUserId(user.getId());
            view.put("candidateId", profile == null ? null : profile.getId());
        } else if ("RECRUITER".equals(user.getUserType())) {
            RecruiterProfile recruiter = companyMapper.findRecruiterByUserId(user.getId());
            if (recruiter != null) {
                view.put("recruiterId", recruiter.getId());
                view.put("companyId", recruiter.getCompanyId());
                view.put("isCompanyAdmin", Boolean.TRUE.equals(recruiter.getIsCompanyAdmin()));
                Company company = companyMapper.findCompanyById(recruiter.getCompanyId());
                if (company != null) {
                    Map<String, Object> companyView = new LinkedHashMap<>();
                    companyView.put("id", company.getId());
                    companyView.put("name", company.getName());
                    companyView.put("companyType", company.getCompanyType());
                    companyView.put("verifiedStatus", company.getVerifiedStatus());
                    view.put("company", companyView);
                }
            }
        } else if ("ADMIN".equals(user.getUserType()) || "AUDITOR".equals(user.getUserType())) {
            view.put("permissions", platformPermissionService.permissions(user));
        }
        return view;
    }
}
