package com.cloudtodo.admin;

import com.cloudtodo.admin.config.AdminProperties;
import com.cloudtodo.admin.security.AdminJwtService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 管理后台 JWT 密钥 fail-fast：缺失、过短、示例占位值都必须启动即失败，
 * 避免生产环境用可猜密钥签发后台全权限令牌。
 */
class AdminJwtServiceTest {

    private static AdminProperties propsWithSecret(String secret) {
        AdminProperties properties = new AdminProperties();
        properties.getJwt().setSecret(secret);
        return properties;
    }

    @Test
    void blankSecretFailsFast() {
        assertThrows(IllegalStateException.class, () -> new AdminJwtService(propsWithSecret(null)));
        assertThrows(IllegalStateException.class, () -> new AdminJwtService(propsWithSecret("   ")));
    }

    @Test
    void shortSecretFailsFast() {
        assertThrows(IllegalStateException.class, () -> new AdminJwtService(propsWithSecret("too-short-secret")));
    }

    @Test
    void examplePlaceholderFailsFast() {
        assertThrows(IllegalStateException.class, () -> new AdminJwtService(propsWithSecret(
                "cloudtodo-admin-dev-secret-key-please-override-in-prod-9876543210")));
    }

    @Test
    void validSecretBuildsService() {
        assertDoesNotThrow(() -> new AdminJwtService(propsWithSecret(
                "unit-test-admin-secret-key-0123456789abcdef")));
    }
}
