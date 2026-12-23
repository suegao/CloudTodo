package com.cloudtodo.admin.security;

import com.cloudtodo.admin.config.AdminProperties;
import com.cloudtodo.admin.entity.AdminUser;
import com.cloudtodo.admin.repository.AdminUserRepository;
import com.cloudtodo.commercial.CommercialErrorCodes;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 仅作用于 /api/admin/** 的独立 JWT 认证过滤器。
 * 令牌来源优先级：Authorization: Bearer（脚本/联调）> HttpOnly Cookie（浏览器，避免 token 落入 localStorage）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminJwtAuthFilter extends OncePerRequestFilter {

    public static final String ROLE_PREFIX = "ROLE_ADMIN_";

    private final AdminJwtService adminJwtService;
    private final AdminUserRepository adminUserRepository;
    private final AdminProperties adminProperties;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = pathOf(request);
        return !("/api/admin".equals(path) || path.startsWith("/api/admin/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String token = resolveToken(request);
            if (StringUtils.hasText(token) && adminJwtService.isValid(token)) {
                Claims claims = adminJwtService.parse(token);
                String aid = claims.get(AdminJwtService.CLAIM_ADMIN_ID, String.class);
                if (StringUtils.hasText(aid)) {
                    AdminUser admin = adminUserRepository.findByExternalIdAndDeletedFalse(aid).orElse(null);
                    if (admin != null) {
                        if (Boolean.FALSE.equals(admin.getStatus())) {
                            SecurityContextHolder.clearContext();
                            writeForbidden(request, response, CommercialErrorCodes.ACCOUNT_DISABLED, "管理员账号已停用");
                            return;
                        }
                        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                                admin, null,
                                List.of(new SimpleGrantedAuthority(ROLE_PREFIX + admin.getRole().name())));
                        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    }
                }
            }
        } catch (Exception e) {
            log.debug("管理员认证上下文处理异常: {}", e.getMessage());
            SecurityContextHolder.clearContext();
        }
        filterChain.doFilter(request, response);
    }

    /** 优先取 Bearer 头，其次取 HttpOnly 会话 Cookie */
    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (StringUtils.hasText(header) && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        String cookieName = adminProperties.getJwt().getCookieName();
        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName()) && StringUtils.hasText(cookie.getValue())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private void writeForbidden(HttpServletRequest request, HttpServletResponse response,
                                String code, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", 403);
        body.put("error", "Forbidden");
        body.put("code", code);
        body.put("message", message);
        body.put("path", pathOf(request));
        objectMapper.writeValue(response.getWriter(), body);
    }

    private static String pathOf(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        return (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) ? uri.substring(ctx.length()) : uri;
    }
}
