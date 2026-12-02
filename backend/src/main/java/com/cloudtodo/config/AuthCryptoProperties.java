package com.cloudtodo.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 认证请求加密配置；默认关闭，避免影响既有明文客户端。 */
@Data
@Component
@ConfigurationProperties(prefix = "app.auth-crypto")
public class AuthCryptoProperties {
    private boolean enabled;
    private String publicKey;
    private String privateKey;
    private String fingerprint;
    private String replayCacheType = "memory";
    private long replayTtlSeconds = 120;
    private long timestampSkewSeconds = 60;
    private boolean rateLimitEnabled = true;
    private int rateLimitMaxAttempts = 20;
    private int rateLimitWindowSeconds = 60;
    private long failureDelayMillis = 500;
}
