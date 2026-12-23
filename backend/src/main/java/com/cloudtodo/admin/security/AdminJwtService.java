package com.cloudtodo.admin.security;

import com.cloudtodo.admin.config.AdminProperties;
import com.cloudtodo.admin.entity.AdminUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

/** 独立管理后台 JWT 服务：使用独立密钥、签发者与 scope=admin 声明，与 C 端彻底隔离。 */
@Slf4j
@Component
public class AdminJwtService {

    public static final String CLAIM_SCOPE = "scope";
    public static final String SCOPE_ADMIN = "admin";
    public static final String CLAIM_ADMIN_ID = "aid";
    public static final String CLAIM_ROLE = "role";
    /** HMAC-SHA256 要求的最小密钥长度（字节） */
    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final long expireHours;
    private final String issuer;

    /**
     * 构造时强校验密钥：缺失/过短/使用仓库内占位值时直接启动失败，
     * 避免生产环境用可猜密钥签发管理后台令牌（等价于后台全权限泄露）。
     */
    public AdminJwtService(AdminProperties properties) {
        String secret = properties.getJwt() == null ? null : properties.getJwt().getSecret();
        if (!StringUtils.hasText(secret)) {
            throw new IllegalStateException(
                    "cloudtodo.admin.jwt.secret 未配置：请通过环境变量 CLOUDTODO_ADMIN_JWT_SECRET 注入至少 "
                            + MIN_SECRET_BYTES + " 字节的随机密钥");
        }
        String trimmed = secret.trim();
        if (trimmed.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "cloudtodo.admin.jwt.secret 长度不足：至少需要 " + MIN_SECRET_BYTES + " 字节");
        }
        if (trimmed.contains("please-override") || trimmed.contains("change-me") || trimmed.equals("secret")) {
            throw new IllegalStateException(
                    "cloudtodo.admin.jwt.secret 仍是示例占位值，请通过 CLOUDTODO_ADMIN_JWT_SECRET 注入真实随机密钥");
        }
        this.key = Keys.hmacShaKeyFor(trimmed.getBytes(StandardCharsets.UTF_8));
        this.expireHours = properties.getJwt().getExpireHours();
        this.issuer = properties.getJwt().getIssuer();
        log.info("管理后台 JWT 已就绪 issuer={} expireHours={}", issuer, expireHours);
    }

    public String generateToken(AdminUser admin) {
        Instant now = Instant.now();
        return Jwts.builder()
                .setIssuer(issuer)
                .setSubject(admin.getUsername())
                .claim(CLAIM_ADMIN_ID, admin.getId())
                .claim(CLAIM_ROLE, admin.getRole().name())
                .claim(CLAIM_SCOPE, SCOPE_ADMIN)
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(expireHours, ChronoUnit.HOURS)))
                .signWith(key)
                .compact();
    }

    public Instant getExpiration(String token) {
        return parse(token).getExpiration().toInstant();
    }

    /** 解析并校验管理后台令牌（签发者 + scope 双重校验） */
    public Claims parse(String token) {
        Claims claims = Jwts.parserBuilder()
                .requireIssuer(issuer)
                .setSigningKey(key)
                .build()
                .parseClaimsJws(token)
                .getBody();
        if (!SCOPE_ADMIN.equals(claims.get(CLAIM_SCOPE, String.class))) {
            throw new IllegalArgumentException("非管理后台签发令牌");
        }
        return claims;
    }

    public boolean isValid(String token) {
        try {
            parse(token);
            return true;
        } catch (Exception e) {
            log.debug("Admin JWT 校验失败: {}", e.getMessage());
            return false;
        }
    }
}
