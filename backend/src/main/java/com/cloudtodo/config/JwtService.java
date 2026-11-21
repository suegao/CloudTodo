package com.cloudtodo.config;

import com.cloudtodo.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

/**
 * JWT 令牌签发与解析（HS256）。
 */
@Slf4j
@Component
public class JwtService {

    private final SecretKey key;
    /** token 有效期（小时），默认 720 = 30 天 */
    private final long expireHours;

    /** 用配置的密钥初始化 HS256 签名 key */
    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expire-hours:720}") long expireHours) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireHours = expireHours;
    }

    /** 为用户签发 JWT（subject=邮箱，claims 含 uid/name） */
    public String generateToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .setSubject(user.getEmail())
                .claim("uid", user.getId())
                .claim("name", user.getDisplayName())
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(expireHours, ChronoUnit.HOURS)))
                .signWith(key)
                .compact();
    }

    /** 从 token 中取过期时间（供响应返回 expiresAt） */
    public Instant getExpiration(String token) {
        return parse(token).getExpiration().toInstant();
    }

    /** 解析并校验签名；签名无效或过期时抛出异常 */
    public Claims parse(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(key)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    /** 校验签名与有效期是否有效（不抛异常，失败仅 debug 日志） */
    public boolean isValid(String token) {
        try {
            parse(token);
            return true;
        } catch (Exception e) {
            log.debug("JWT 校验失败: {}", e.getMessage());
            return false;
        }
    }
}
