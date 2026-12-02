package com.cloudtodo.config;

import com.cloudtodo.entity.BaseEntity;
import com.cloudtodo.entity.User;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/**
 * JPA 审计配置：createdAt/updatedAt/createdBy/updatedBy 自动填充。
 * 创建人/修改人取当前登录用户 ID（JWT 与 API Key 两种凭据的 principal 均为 User 实体）；
 * 无认证上下文的系统写库（注册建号、API Key 认证节流更新 lastUsedAt 等）默认填充 SYSTEM。
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorAware", dateTimeProviderRef = "dateTimeProvider")
public class JpaAuditConfig {

    @Bean
    public org.springframework.data.auditing.DateTimeProvider dateTimeProvider() {
        return () -> java.util.Optional.of(java.time.LocalDateTime.now(java.time.ZoneOffset.UTC));
    }

    /** 审计人提供者：principal 为 User 时取其 id，否则（系统写库）填 SYSTEM */
    @Bean
    public AuditorAware<String> auditorAware() {
        return () -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof User user) {
                return Optional.of(user.getId());
            }
            return Optional.of(BaseEntity.SYSTEM);
        };
    }
}
