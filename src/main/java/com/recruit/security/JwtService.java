/*
 * 文件说明：JWT 服务：签发和解析访问令牌，携带用户与角色信息及签发时间。
 * 主要公开能力：generate、parse、parseToken。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Service
public class JwtService {

    private final SecretKey key;
    private final long expireMinutes;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expire-minutes:1440}") long expireMinutes) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireMinutes = expireMinutes;
    }

    // 方法说明：generate：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public String generate(AuthUser user) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("uid", user.userId());
        claims.put("role", user.role());
        claims.put("cid", user.candidateId());
        claims.put("rid", user.recruiterId());
        claims.put("coid", user.companyId());
        Date now = new Date();
        claims.put("iatms", now.getTime());
        return Jwts.builder()
                .subject(String.valueOf(user.userId()))
                .claims(claims)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expireMinutes * 60_000L))
                .signWith(key)
                .compact();
    }

    // 方法说明：parse：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public AuthUser parse(String token) {
        ParsedToken parsed = parseToken(token);
        return parsed == null ? null : parsed.user();
    }

    // 方法说明：parseToken：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public ParsedToken parseToken(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(token).getPayload();
            AuthUser user = new AuthUser(
                    toLong(claims.get("uid")),
                    str(claims.get("role")),
                    toLong(claims.get("cid")),
                    toLong(claims.get("rid")),
                    toLong(claims.get("coid"))
            );
            Object issuedAtClaim = claims.get("iatms");
            long issuedAt = issuedAtClaim instanceof Number number ? number.longValue()
                    : (claims.getIssuedAt() == null ? 0L : claims.getIssuedAt().getTime());
            return new ParsedToken(user, issuedAt);
        } catch (Exception e) {
            return null;
        }
    }

    public record ParsedToken(AuthUser user, long issuedAtMillis) {
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        return Long.parseLong(value.toString());
    }

    private String str(Object value) {
        return value == null ? null : value.toString();
    }
}
