/*
 * 文件说明：JWT 认证过滤器：解析 token、检查账号与招聘成员状态、校验会话失效时间并写入 SecurityContext。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.security;

import com.recruit.domain.RecruiterProfile;
import com.recruit.domain.UserAccount;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.UserMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final CompanyMapper companyMapper;

    public JwtAuthFilter(JwtService jwtService, UserMapper userMapper, CompanyMapper companyMapper) {
        this.jwtService = jwtService;
        this.userMapper = userMapper;
        this.companyMapper = companyMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            JwtService.ParsedToken parsedToken = jwtService.parseToken(token);
            AuthUser parsed = parsedToken == null ? null : parsedToken.user();
            AuthUser user = parsed == null ? null : currentUser(parsed);
            if (user != null) {
                Long invalidBefore = userMapper.findTokenInvalidBefore(user.userId());
                if (invalidBefore != null && parsedToken.issuedAtMillis() <= invalidBefore) {
                    user = null;
                }
            }
            if (user != null && user.role() != null) {
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(user, null,
                                List.of(new SimpleGrantedAuthority("ROLE_" + user.role())));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }
        filterChain.doFilter(request, response);
    }

    private AuthUser currentUser(AuthUser parsed) {
        UserAccount account = userMapper.findUserById(parsed.userId());
        if (account == null || !"ACTIVE".equals(account.getStatus())) {
            return null;
        }
        if ("RECRUITER".equals(parsed.role())) {
            RecruiterProfile recruiter = companyMapper.findRecruiterByUserId(parsed.userId());
            if (recruiter == null || !"ACTIVE".equals(recruiter.getStatus())) {
                return null;
            }
            return new AuthUser(parsed.userId(), parsed.role(), null,
                    recruiter.getId(), recruiter.getCompanyId());
        }
        return parsed;
    }
}
