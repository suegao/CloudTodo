package com.cloudtodo.config;

import com.cloudtodo.commercial.CommercialErrorCodes;
import com.cloudtodo.commercial.Feature;
import com.cloudtodo.commercial.service.EntitlementService;
import com.cloudtodo.entity.ApiKey;
import com.cloudtodo.entity.User;
import com.cloudtodo.repository.UserRepository;
import com.cloudtodo.service.ApiKeyService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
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
import java.util.Optional;

/**
 * 请求认证注入，principal 统一为 User 实体，业务层经 CurrentUserService 取用无感。
 * 支持两种凭据：
 * - Authorization: Bearer <JWT>   → ROLE_USER（Web 登录，全部鉴权接口可用）
 * - Authorization: Bearer ctk_… 或 X-Api-Key 头 → ROLE_APIKEY（仅 /mcp/** 可用，边界见 SecurityConfig）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    /** Web 登录凭据对应角色（全部鉴权接口可用） */
    public static final String ROLE_USER = "ROLE_USER";
    /** API Key 凭据对应角色（仅 /mcp/** 可用） */
    public static final String ROLE_APIKEY = "ROLE_APIKEY";

    private static final String API_KEY_PREFIX = "ctk_";

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final ApiKeyService apiKeyService;
    private final EntitlementService entitlementService;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = pathOf(request);
        return "/api/admin".equals(path) || path.startsWith("/api/admin/");
    }

    /** 每请求识别凭据类型并注入认证上下文；命中停用账号或 MCP 未买断直接返回 403 */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        User resolvedUser = null;
        try {
            String apiKey = extractApiKey(request);
            if (apiKey != null) {
                resolvedUser = authenticateApiKey(request, apiKey);
            } else {
                String header = request.getHeader("Authorization");
                if (StringUtils.hasText(header) && header.startsWith("Bearer ")) {
                    resolvedUser = authenticateJwt(request, header.substring(7));
                }
            }
        } catch (Exception e) {
            log.debug("请求认证解析失败: {}", e.getMessage());
            SecurityContextHolder.clearContext();
            resolvedUser = null;
        }
        if (resolvedUser != null) {
            if (Boolean.FALSE.equals(resolvedUser.getStatus())) {
                SecurityContextHolder.clearContext();
                writeForbidden(request, response, CommercialErrorCodes.ACCOUNT_DISABLED, "账号已停用，请联系管理员");
                return;
            }
            String path = pathOf(request);
            if (("/mcp".equals(path) || path.startsWith("/mcp/"))
                    && !entitlementService.hasFeature(resolvedUser.getId(), Feature.MCP_ACCESS)) {
                SecurityContextHolder.clearContext();
                writeForbidden(request, response, CommercialErrorCodes.PRO_REQUIRED,
                        "MCP 接入需要 CloudTodo Pro 永久买断版，请前往设置-会员与存储开通");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    /** 识别 API Key：Bearer ctk_… 优先，无 Bearer 时回退 X-Api-Key 头 */
    private String extractApiKey(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (StringUtils.hasText(header) && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            return token.startsWith(API_KEY_PREFIX) ? token : null;
        }
        return request.getHeader("X-Api-Key");
    }

    /** API Key 认证：哈希比对命中后以 ROLE_APIKEY 注入上下文 */
    private User authenticateApiKey(HttpServletRequest request, String rawKey) {
        Optional<ApiKey> found = apiKeyService.authenticate(rawKey);
        if (found.isEmpty()) {
            return null;
        }
        User user = found.get().getUser();
        setAuthentication(request, user, ROLE_APIKEY);
        return user;
    }

    /** JWT 认证：校验签名与有效期，拒绝管理后台令牌，按 uid 加载用户后以 ROLE_USER 注入上下文 */
    private User authenticateJwt(HttpServletRequest request, String token) {
        if (!jwtService.isValid(token)) {
            return null;
        }
        Claims claims = jwtService.parse(token);
        if ("admin".equals(claims.get("scope", String.class))) {
            return null;
        }
        String uid = claims.get("uid", String.class);
        if (!StringUtils.hasText(uid)) {
            return null;
        }
        Optional<User> found = userRepository.findByExternalId(uid);
        found.ifPresent(user -> setAuthentication(request, user, ROLE_USER));
        return found.orElse(null);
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

    /** 组装 UsernamePasswordAuthenticationToken 并写入 SecurityContext（principal 为 User 实体） */
    private void setAuthentication(HttpServletRequest request, User user, String role) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority(role)));
        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
