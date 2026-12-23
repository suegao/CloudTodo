package com.cloudtodo;

import com.cloudtodo.commercial.entity.Order;
import com.cloudtodo.commercial.entity.OrderChannel;
import com.cloudtodo.commercial.entity.PayStatus;
import com.cloudtodo.commercial.entity.Product;
import com.cloudtodo.commercial.entity.ProductType;
import com.cloudtodo.commercial.payment.PaymentCreateResult;
import com.cloudtodo.commercial.payment.PaymentVerifyResult;
import com.cloudtodo.commercial.payment.VibePayProperties;
import com.cloudtodo.commercial.payment.VibePayProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** VibePayProvider 单元测试：内存 2048 位 RSA 密钥验证下单签名与回调验签。 */
class VibePayProviderUnitTest {

    @Test
    void createPaymentAndVerifyWebhookWithRsa2() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair pair = kpg.generateKeyPair();
        String priv = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
        String pub = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());

        VibePayProperties props = new VibePayProperties();
        props.setEnabled(true);
        props.setAppId("2026000000000001");
        props.setPrivateKey(priv);
        props.setAlipayPublicKey(pub);
        props.setNotifyUrl("https://example.com/api/billing/webhook/vibepay");

        VibePayProvider provider = new VibePayProvider(props, new ObjectMapper());
        Order order = Order.builder()
                .orderNo("CT20261222000001")
                .userId("u-1")
                .productId("p-1")
                .productCodeSnapshot("LIFETIME_PRO")
                .amountCents(9900L)
                .channel(OrderChannel.VIBEPAY)
                .payStatus(PayStatus.PENDING)
                .build();
        Product product = Product.builder()
                .code("LIFETIME_PRO")
                .name("CloudTodo Pro 永久买断版")
                .productType(ProductType.LICENSE)
                .priceCents(9900L)
                .enabled(true)
                .build();

        PaymentCreateResult created = provider.createPayment(order, product);
        assertNotNull(created.payUrl());
        assertTrue(created.payUrl().contains("sign="));
        String decodedUrl = java.net.URLDecoder.decode(created.payUrl(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(decodedUrl.contains("\"total_amount\":\"99.00\""));

        TreeMap<String, String> params = new TreeMap<>();
        params.put("out_trade_no", "CT20261222000001");
        params.put("trade_no", "2026122222001400001");
        params.put("trade_status", "TRADE_SUCCESS");
        params.put("total_amount", "99.00");
        String sign = VibePayProvider.signRsa2(VibePayProvider.buildSignContent(params), priv);
        params.put("sign", sign);
        params.put("sign_type", "RSA2");

        PaymentVerifyResult ok = provider.verifyWebhook(params, null, Map.of());
        assertTrue(ok.signatureValid());
        assertTrue(ok.tradePaid());
        assertEquals(9900L, ok.amountCents());

        // 篡改金额导致验签失败
        params.put("total_amount", "0.01");
        PaymentVerifyResult tampered = provider.verifyWebhook(params, null, Map.of());
        assertFalse(tampered.signatureValid());
    }
}
