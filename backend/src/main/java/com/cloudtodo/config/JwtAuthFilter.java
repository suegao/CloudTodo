package com.cloudtodo.config;

import com.cloudtodo.entity.ApiKey;
import com.cloudtodo.entity.User;
import com.cloudtodo.repository.UserRepository;
import com.cloudtodo.service.ApiKeyService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * 请求认证注入，principal 统一为 User 实体，业务层经 CurrentUserService 取用无感。
 * 支持两种凭据：
 * - Authorization: Bearer <JWT>   → ROLE_USER（Web 登录，全部鉴权接口可用）
 * - Authorization: Bearer ctk_… 或 X-Api-Key 头 → ROLE_APIKEY（仅 /mcp/** 可用，边界见 SecurityConfig）
 */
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

    /** 每请求识别凭据类型并注入认证上下文；任何认证异常静默清空上下文（交给授权层返回 401） */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String apiKey = extractApiKey(request);
            if (apiKey != null) {
                authenticateApiKey(request, apiKey);
            } else {
                String header = request.getHeader("Authorization");
                if (StringUtils.hasText(header) && header.startsWith("Bearer ")) {
                    authenticateJwt(request, header.substring(7));
                }
            }
        } catch (Exception e) {
            SecurityContextHolder.clearContext();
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
    private void authenticateApiKey(HttpServletRequest request, String rawKey) {
        Optional<ApiKey> found = apiKeyService.authenticate(rawKey);
        found.ifPresent(key -> setAuthentication(request, key.getUser(), ROLE_APIKEY));
    }

    /** JWT 认证：校验签名与有效期，按 uid 加载用户后以 ROLE_USER 注入上下文 */
    private void authenticateJwt(HttpServletRequest request, String token) {
        if (!jwtService.isValid(token)) {
            return;
        }
        String uid = jwtService.parse(token).get("uid", String.class);
        userRepository.findByExternalId(uid)
                .ifPresent(user -> setAuthentication(request, user, ROLE_USER));
    }

    /** 组装 UsernamePasswordAuthenticationToken 并写入 SecurityContext（principal 为 User 实体） */
    private void setAuthentication(HttpServletRequest request, User user, String role) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority(role)));
        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
