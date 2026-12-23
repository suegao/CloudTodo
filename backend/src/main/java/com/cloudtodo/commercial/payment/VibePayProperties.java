package com.cloudtodo.commercial.payment;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 支付宝 VibePay 基础收款 API 配置（默认关闭，密钥均由环境变量注入）。 */
@Data
@Component
@ConfigurationProperties(prefix = "cloudtodo.payment.vibepay")
public class VibePayProperties {
    private boolean enabled = false;
    private String gatewayUrl = "https://openapi.alipay.com/gateway.do";
    private String appId = "";
    private String privateKey = "";
    private String alipayPublicKey = "";
    /** 可选：收款方 seller_id，配置后参与回调校验，防跨账号重放 */
    private String sellerId = "";
    private String notifyUrl = "";
    private String returnUrl = "";
    private String signType = "RSA2";
}
