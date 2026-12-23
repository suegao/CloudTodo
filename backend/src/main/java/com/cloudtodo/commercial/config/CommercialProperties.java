package com.cloudtodo.commercial.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** 商业化与部署模式配置（前缀：cloudtodo）。 */
@Data
@Component
@ConfigurationProperties(prefix = "cloudtodo")
public class CommercialProperties {
    /** 部署模式：self-hosted（默认，自部署） | saas */
    private String deployMode = "self-hosted";
    /** 商业化参数 */
    private Commercial commercial = new Commercial();
    /** C 端接口 CORS 允许来源模式（默认放开，生产建议收敛） */
    private Cors cors = new Cors();

    public boolean isSelfHosted() {
        return "self-hosted".equalsIgnoreCase(deployMode == null ? "" : deployMode.trim());
    }

    @Data
    public static class Commercial {
        /** 免费用户默认附件总配额（字节），默认 100MB（仅 saas 模式生效） */
        private long freeStorageQuotaBytes = 104_857_600L;
        /** 待支付订单超时关闭时长（分钟） */
        private long pendingOrderExpireMinutes = 120L;
        /** 下单幂等窗口（分钟）：同用户同商品在该窗口内复用未支付订单，避免重复点击堆单 */
        private long pendingOrderReuseMinutes = 5L;
    }

    @Data
    public static class Cors {
        /** 允许的来源模式列表，逗号分隔；默认 * 表示放开（携带凭据时仍由浏览器按来源回显） */
        private List<String> allowedOriginPatterns = new ArrayList<>(List.of("*"));
    }
}
