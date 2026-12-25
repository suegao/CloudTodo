package com.cloudtodo.config;

import com.cloudtodo.admin.config.AdminProperties;
import com.cloudtodo.admin.entity.AdminRole;
import com.cloudtodo.admin.security.AdminJwtAuthFilter;
import com.cloudtodo.commercial.config.CommercialProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Spring Security 配置：无状态 JWT 认证 + CORS。
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final AdminJwtAuthFilter adminJwtAuthFilter;
    private final ObjectMapper objectMapper;
    private final AuthRequestDecryptionFilter authRequestDecryptionFilter;
    private final CommercialProperties commercialProperties;
    private final AdminProperties adminProperties;

    /** 禁止 Servlet 容器重复注册 AdminJwtAuthFilter，仅在 /api/admin/** 安全链内执行 */
    @Bean
    public FilterRegistrationBean<AdminJwtAuthFilter> adminJwtAuthFilterRegistration(AdminJwtAuthFilter filter) {
        FilterRegistrationBean<AdminJwtAuthFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    /** 同理禁用 JwtAuthFilter 的容器级注册：认证只由安全过滤链执行一次（避免每请求解析两次凭据） */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> jwtAuthFilterRegistration(JwtAuthFilter filter) {
        FilterRegistrationBean<JwtAuthFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    /** BCrypt 密码编码器（注册存哈希 / 登录比对） */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** 按邮箱加载用户（供认证管理器使用，实际登录校验在 AuthService） */
    @Bean
    public UserDetailsService userDetailsService(com.cloudtodo.repository.UserRepository userRepository) {
        return email -> userRepository.findByEmail(email)
                .<org.springframework.security.core.userdetails.UserDetails>map(u ->
                        org.springframework.security.core.userdetails.User
                                .withUsername(u.getEmail())
                                .password(u.getPasswordHash())
                                .authorities(List.of())
                                .build())
                .orElseThrow(() -> new UsernameNotFoundException("用户不存在: " + email));
    }

    /** 认证管理器（当前项目登录不走表单流程，保留以备扩展） */
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    /** 独立管理后台安全过滤链：仅匹配 /api/admin/**，使用独立 AdminJwtAuthFilter，与 C 端彻底隔离 */
    @Bean
    @Order(1)
    public SecurityFilterChain adminSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/admin/**")
                .csrf(csrf -> csrf.disable())
                // 管理后台使用独立 CORS 白名单，不复用 C 端的 * 放开策略
                .cors(cors -> cors.configurationSource(adminCorsConfigurationSource()))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> h.contentSecurityPolicy(csp -> csp.policyDirectives(
                        "default-src 'none'; frame-ancestors 'none'; base-uri 'none'")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/api/admin/**").permitAll()
                        .requestMatchers("/api/admin/auth/login").permitAll()
                        .anyRequest().hasAnyAuthority(
                                AdminJwtAuthFilter.ROLE_PREFIX + AdminRole.SUPER_ADMIN.name(),
                                AdminJwtAuthFilter.ROLE_PREFIX + AdminRole.OPS.name()))
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint(this::writeAdmin401)
                        .accessDeniedHandler(this::writeAdmin403))
                .addFilterBefore(adminJwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** 安全过滤链：无状态 + CORS + 放行规则（注释见各 requestMatchers）+ JWT 过滤器前置 */
    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> h.frameOptions(fo -> fo.sameOrigin())) // H2 控制台
                .authorizeHttpRequests(auth -> auth
                        // 认证接口
                        .requestMatchers("/api/auth/**").permitAll()
                        // 支付异步回调（签名校验由 Controller/Service 负责）
                        .requestMatchers("/api/billing/webhook/**").permitAll()
                        // H2 控制台
                        .requestMatchers("/h2-console/**").permitAll()
                        // 静态 Web 端资源（Vite 构建产物：index.html + /assets/** 哈希资源 + manifest 等）
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/icons/**",
                                "/vite.svg", "/manifest.webmanifest", "/favicon.ico", "/error").permitAll()
                        // Swagger UI 静态资源（页面与 OpenAPI JSON 仍需 JWT）
                        .requestMatchers(HttpMethod.GET, "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        // MCP 端点：Web 登录 JWT 或 API Key 均可
                        .requestMatchers("/mcp/**").hasAnyAuthority(JwtAuthFilter.ROLE_USER, JwtAuthFilter.ROLE_APIKEY)
                        // 其余接口仅限 Web 登录 JWT（API Key 只开放 MCP）
                        .anyRequest().hasAuthority(JwtAuthFilter.ROLE_USER))
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint(this::write401)
                        .accessDeniedHandler(this::write403))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(authRequestDecryptionFilter, JwtAuthFilter.class);
        return http.build();
    }

    /** 管理后台未认证返回 JSON 401 */
    private void writeAdmin401(HttpServletRequest request, HttpServletResponse response, Exception e) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), Map.of(
                "status", 401,
                "error", "Unauthorized",
                "message", "管理员未登录或登录已过期"));
    }

    /** 管理后台权限不足返回 JSON 403 */
    private void writeAdmin403(HttpServletRequest request, HttpServletResponse response,
                               org.springframework.security.access.AccessDeniedException e) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), Map.of(
                "status", 403,
                "error", "Forbidden",
                "message", "无管理后台访问权限"));
    }

    /** 未认证（无凭据/凭据无效）返回 JSON 401 */
    private void write401(HttpServletRequest request, HttpServletResponse response, Exception e) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), Map.of(
                "status", 401,
                "error", "Unauthorized",
                "message", "未登录或登录已过期，请重新登录"));
    }

    /** 已认证但权限不足（如用 API Key 访问 REST 接口） */
    private void write403(HttpServletRequest request, HttpServletResponse response,
                          org.springframework.security.access.AccessDeniedException e) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), Map.of(
                "status", 403,
                "error", "Forbidden",
                "message", "API Key 仅限 MCP 端点使用，请使用登录凭据访问"));
    }

    /** CORS 配置：来源模式由 cloudtodo.cors.allowed-origin-patterns 控制（默认放开，生产建议收敛） */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(commercialProperties.getCors().getAllowedOriginPatterns());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    /**
     * 管理后台专用 CORS：只允许 cloudtodo.admin.cors.allowed-origins 中的白名单来源，
     * 避免后台接口被任意站点以浏览器的凭据调用。
     */
    @Bean
    public CorsConfigurationSource adminCorsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(adminProperties.getCors().getAllowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/admin/**", config);
        return source;
    }
}
