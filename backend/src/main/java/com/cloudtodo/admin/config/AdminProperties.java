package com.cloudtodo.admin.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** 独立管理后台配置（前缀：cloudtodo.admin）。 */
@Data
@Component
@ConfigurationProperties(prefix = "cloudtodo.admin")
public class AdminProperties {
    private Jwt jwt = new Jwt();
    private Init init = new Init();
    private Cors cors = new Cors();

    @Data
    public static class Jwt {
        /** 管理后台 JWT 密钥，必须由环境变量注入（至少 32 字节），为空则启动失败 */
        private String secret;
        private long expireHours = 24L;
        private String issuer = "cloudtodo-admin";
        /** 会话 Cookie 名称（HttpOnly） */
        private String cookieName = "ct_admin_token";
        /** Cookie 是否仅 HTTPS 下发；生产建议 true */
        private boolean cookieSecure = false;
    }

    @Data
    public static class Init {
        private String username = "";
        private String password = "";
        /** 非 dev profile 下随机初始密码落盘位置，避免明文进日志 */
        private String passwordFile = "./data/admin-init-password.txt";
    }

    @Data
    public static class Cors {
        /** 管理后台允许来源白名单（不与 C 端共享，默认仅本地开发端口） */
        private List<String> allowedOrigins = new ArrayList<>(
                List.of("http://localhost:5174", "http://127.0.0.1:5174"));
    }
}
