package com.cloudtodo.admin.controller;

import com.cloudtodo.admin.config.AdminProperties;
import com.cloudtodo.admin.dto.AdminAuthDtos.AdminProfile;
import com.cloudtodo.admin.dto.AdminAuthDtos.CapabilitiesResponse;
import com.cloudtodo.admin.dto.AdminAuthDtos.LoginRequest;
import com.cloudtodo.admin.dto.AdminAuthDtos.LoginResponse;
import com.cloudtodo.admin.dto.AdminAuthDtos.MenuItem;
import com.cloudtodo.admin.entity.AdminUser;
import com.cloudtodo.admin.repository.AdminUserRepository;
import com.cloudtodo.admin.security.AdminJwtService;
import com.cloudtodo.admin.security.CurrentAdminService;
import com.cloudtodo.commercial.CommercialErrorCodes;
import com.cloudtodo.commercial.config.CommercialProperties;
import com.cloudtodo.exception.ApiException;
import com.cloudtodo.exception.UnauthorizedException;
import com.cloudtodo.service.AuthRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/** 管理后台认证与部署能力下发接口。 */
@Slf4j
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminAuthController {

    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminJwtService adminJwtService;
    private final CurrentAdminService currentAdminService;
    private final CommercialProperties commercialProperties;
    private final AdminProperties adminProperties;
    private final AuthRateLimiter authRateLimiter;

    /**
     * 管理员登录。
     * 刻意不加 @Transactional：失败路径里的限流器会做递增延迟（最长 5s），
     * 若在事务内会长时间占用数据库连接池连接。
     */
    @PostMapping("/auth/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req,
                              HttpServletRequest request,
                              HttpServletResponse response) {
        String username = req.username().trim();
        String ip = clientIp(request);
        // 管理后台是高权限入口，复用 C 端同一套「IP + 账号」窗口限流，防暴力破解
        authRateLimiter.check(ip, username);
        try {
            AdminUser admin = adminUserRepository.findByUsernameAndDeletedFalse(username)
                    .orElseThrow(() -> new UnauthorizedException("用户名或密码错误"));
            if (!passwordEncoder.matches(req.password(), admin.getPasswordHash())) {
                log.warn("管理员登录失败：密码错误 username={} ip={}", username, ip);
                throw new UnauthorizedException("用户名或密码错误");
            }
            if (Boolean.FALSE.equals(admin.getStatus())) {
                throw ApiException.forbidden(CommercialErrorCodes.ACCOUNT_DISABLED, "管理员账号已停用");
            }
            admin.setLastLoginAt(LocalDateTime.now(ZoneOffset.UTC));
            adminUserRepository.save(admin);

            String token = adminJwtService.generateToken(admin);
            writeSessionCookie(response, token);
            authRateLimiter.success(ip, username);
            log.info("管理员登录成功 username={} role={} ip={}", admin.getUsername(), admin.getRole(), ip);
            return new LoginResponse(token, adminJwtService.getExpiration(token), toProfile(admin));
        } catch (RuntimeException e) {
            authRateLimiter.failure(ip, username);
            throw e;
        }
    }

    /** 退出登录：清除 HttpOnly 会话 Cookie（无状态 JWT 无服务端吊销，客户端丢弃即失效） */
    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(adminProperties.getJwt().getCookieName(), "")
                .httpOnly(true)
                .secure(adminProperties.getJwt().isCookieSecure())
                .path("/api/admin")
                .sameSite("Strict")
                .maxAge(Duration.ZERO)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/auth/me")
    public AdminProfile me() {
        return toProfile(currentAdminService.get());
    }

    /** 根据 deployMode 动态下发管理后台菜单与能力清单。 */
    @GetMapping("/capabilities")
    public CapabilitiesResponse capabilities() {
        boolean selfHosted = commercialProperties.isSelfHosted();
        if (selfHosted) {
            return new CapabilitiesResponse(
                    commercialProperties.getDeployMode(),
                    List.of(
                            new MenuItem("dashboard", "概览看板", "/dashboard"),
                            new MenuItem("users", "用户管理", "/users"),
                            new MenuItem("licenses", "License 激活", "/licenses")
                    ),
                    List.of("USER_MANAGEMENT", "STORAGE_OVERVIEW", "LICENSE_ACTIVATION")
            );
        }
        return new CapabilitiesResponse(
                commercialProperties.getDeployMode(),
                List.of(
                        new MenuItem("dashboard", "概览看板", "/dashboard"),
                        new MenuItem("users", "用户管理", "/users"),
                        new MenuItem("orders", "订单管理", "/orders"),
                        new MenuItem("products", "商品与兑换码", "/products"),
                        new MenuItem("licenses", "License 授权", "/licenses")
                ),
                List.of("USER_MANAGEMENT", "ORDER_MANAGEMENT", "PRODUCT_MANAGEMENT",
                        "REDEEM_CODES", "LICENSE_MANAGEMENT", "STORAGE_QUOTA")
        );
    }

    /** 下发 HttpOnly + SameSite=Strict 会话 Cookie，避免 token 存储于 localStorage 被 XSS 读取 */
    private void writeSessionCookie(HttpServletResponse response, String token) {
        ResponseCookie cookie = ResponseCookie.from(adminProperties.getJwt().getCookieName(), token)
                .httpOnly(true)
                .secure(adminProperties.getJwt().isCookieSecure())
                .path("/api/admin")
                .sameSite("Strict")
                .maxAge(Duration.ofHours(adminProperties.getJwt().getExpireHours()))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }

    private static AdminProfile toProfile(AdminUser a) {
        Instant lastLogin = a.getLastLoginAt() == null ? null : a.getLastLoginAt().toInstant(ZoneOffset.UTC);
        return new AdminProfile(a.getId(), a.getUsername(), a.getDisplayName(), a.getRole(), lastLogin);
    }
}
