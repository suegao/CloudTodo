package com.cloudtodo;

import com.cloudtodo.commercial.config.FallbackProductSeedRunner;
import com.cloudtodo.commercial.dto.OrderDto;
import com.cloudtodo.commercial.entity.License;
import com.cloudtodo.commercial.entity.LicenseStatus;
import com.cloudtodo.commercial.entity.Order;
import com.cloudtodo.commercial.entity.OrderChannel;
import com.cloudtodo.commercial.entity.PayStatus;
import com.cloudtodo.commercial.entity.Product;
import com.cloudtodo.commercial.entity.RedeemCode;
import com.cloudtodo.commercial.entity.UserEntitlement;
import com.cloudtodo.commercial.repository.LicenseRepository;
import com.cloudtodo.commercial.repository.OrderRepository;
import com.cloudtodo.commercial.repository.ProductRepository;
import com.cloudtodo.commercial.repository.UserEntitlementRepository;
import com.cloudtodo.commercial.service.OrderService;
import com.cloudtodo.commercial.service.PendingOrderCloseScheduler;
import com.cloudtodo.commercial.service.RedeemCodeService;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.BadRequestException;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 商业化核心链路测试：权益初始化、Pro 门禁、账号停用、兑换码/回调幂等、退款联动回收。 */
class CommercialFlowTest extends ApiTestBase {

    @Autowired private ProductRepository productRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private LicenseRepository licenseRepository;
    @Autowired private OrderService orderService;
    @Autowired private RedeemCodeService redeemCodeService;
    @Autowired private UserEntitlementRepository entitlementRepository;
    @Autowired private PendingOrderCloseScheduler pendingOrderCloseScheduler;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private static final String MCP_INIT = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{
            "protocolVersion":"2025-06-18","capabilities":{},
            "clientInfo":{"name":"commercial-test","version":"1.0"}}}""";

    @Test
    void registerInitializesDefaultFreeEntitlement() throws Exception {
        String email = randomEmail();
        String token = registerAndLogin(email);
        User user = userRepository.findByEmail(email).orElseThrow();
        UserEntitlement ent = entitlementRepository.findByUserIdAndDeletedFalse(user.getId()).orElseThrow();
        assertFalse(ent.getProLifetime());
        assertNull(ent.getCloudExpireAt());

        mockMvc.perform(get("/api/billing/entitlement").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deployMode").value("saas"))
                .andExpect(jsonPath("$.proLifetime").value(false))
                .andExpect(jsonPath("$.storageQuotaEnforced").value(true))
                .andExpect(jsonPath("$.vibepayEnabled").value(false));
    }

    @Test
    void freeUserBlockedFromApiKeyCreateAndMcp_butCanListAndRevokeAfterDowngrade() throws Exception {
        String email = randomEmail();
        String token = registerAndLogin(email);

        // 未买断：创建 API Key -> 403 PRO_REQUIRED
        mockMvc.perform(post("/api/keys")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"free-key\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRO_REQUIRED"));

        // 未买断：访问 /mcp -> 403 PRO_REQUIRED
        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MCP_INIT))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRO_REQUIRED"));

        // 开通 Pro 后创建 Key 并访问 MCP 成功
        User user = grantProByEmail(email);
        MvcResult createdRes = mockMvc.perform(post("/api/keys")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"pro-key\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode createdNode = objectMapper.readTree(createdRes.getResponse().getContentAsString(StandardCharsets.UTF_8));
        String keyId = createdNode.get("id").asText();
        String rawKey = createdNode.get("key").asText();

        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + rawKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MCP_INIT))
                .andExpect(status().isOk());

        // 降级后：MCP 与新建 Key 被拒，但列表查询与吊销仍放行
        UserEntitlement ent = entitlementRepository.findByUserIdAndDeletedFalse(user.getId()).orElseThrow();
        ent.setProLifetime(false);
        entitlementRepository.save(ent);

        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + rawKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MCP_INIT))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PRO_REQUIRED"));

        mockMvc.perform(get("/api/keys").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(keyId));

        mockMvc.perform(delete("/api/keys/" + keyId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void disabledUserRejectedOnJwtApiKeyAndLogin() throws Exception {
        String email = randomEmail();
        String token = registerAndLogin(email);
        User user = grantProByEmail(email);
        String rawKey = objectMapper.readTree(mockMvc.perform(post("/api/keys")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"active-key\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8)).get("key").asText();

        user.setStatus(false);
        userRepository.save(user);

        mockMvc.perform(get("/api/tasks").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));

        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + rawKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MCP_INIT))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "pass1234"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
    }

    @Test
    void vibepayDisabledReturns503OnOrderCreate() throws Exception {
        String token = registerAndLogin();
        Product pro = productRepository.findByCodeAndDeletedFalse(FallbackProductSeedRunner.SKU_LIFETIME_PRO).orElseThrow();
        mockMvc.perform(post("/api/billing/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("productId", pro.getId()))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("PAYMENT_UNAVAILABLE"));
    }

    /** 渠道异常时必须回 200 + "failure"（让网关重试），而不是 500/406 */
    @Test
    void webhookReturnsFailureTextWhenChannelUnavailable() throws Exception {
        mockMvc.perform(post("/api/billing/webhook/vibepay")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("out_trade_no", "CT20260101000000000000000001")
                        .param("trade_status", "TRADE_SUCCESS")
                        .param("total_amount", "99.00"))
                .andExpect(status().isOk())
                .andExpect(content().string("failure"));
    }

    /** 超时未支付订单由定时任务置为 CLOSED，避免长期占用订单号与污染对账 */
    @Test
    void pendingOrderClosedByScheduler() {
        String email = randomEmail();
        User user = userRepository.save(User.builder()
                .email(email)
                .passwordHash("$2a$10$0123456789012345678901234567890123456789012345678901")
                .displayName("超时订单用户")
                .build());
        Product pro = productRepository.findByCodeAndDeletedFalse(FallbackProductSeedRunner.SKU_LIFETIME_PRO).orElseThrow();
        Order stale = orderRepository.save(Order.builder()
                .orderNo("CT-STALE-" + System.nanoTime())
                .userId(user.getId())
                .productId(pro.getId())
                .productCodeSnapshot(pro.getCode())
                .amountCents(pro.getPriceCents())
                .channel(OrderChannel.VIBEPAY)
                .payStatus(PayStatus.PENDING)
                .build());
        // createTime 由 JPA Auditing 强制写入，需用 SQL 回拨模拟「5 小时前的待支付订单」
        jdbcTemplate.update("update orders set create_time = ? where external_id = ?",
                LocalDateTime.now(ZoneOffset.UTC).minusHours(5), stale.getId());

        pendingOrderCloseScheduler.closeExpiredPendingOrders();

        Order reloaded = orderRepository.findByExternalIdAndDeletedFalse(stale.getId()).orElseThrow();
        assertEquals(PayStatus.CLOSED, reloaded.getPayStatus(), "超时订单应被关闭");
    }

    @Test
    void redeemCode_grantsProAndCloud_preventsDoubleRedeemAndVoid() throws Exception {
        String email = randomEmail();
        String token = registerAndLogin(email);
        User user = userRepository.findByEmail(email).orElseThrow();
        Product pro = productRepository.findByCodeAndDeletedFalse(FallbackProductSeedRunner.SKU_LIFETIME_PRO).orElseThrow();
        Product cloud = productRepository.findByCodeAndDeletedFalse(FallbackProductSeedRunner.SKU_CLOUD_1Y_5G).orElseThrow();

        List<RedeemCode> proCodes = redeemCodeService.generateBatch(pro.getId(), 2, "TEST-PRO", "test");
        String code1 = proCodes.get(0).getCode();
        String voidCode = proCodes.get(1).getCode();
        redeemCodeService.voidCode(proCodes.get(1).getId());

        // 核销 Pro 兑换码
        mockMvc.perform(post("/api/billing/redeem")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", code1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entitlement.proLifetime").value(true))
                .andExpect(jsonPath("$.entitlement.licenses[0].licenseStatus").value("ACTIVE"));

        // 重复核销 -> 409
        mockMvc.perform(post("/api/billing/redeem")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", code1))))
                .andExpect(status().isConflict());

        // 已作废 -> 400
        mockMvc.perform(post("/api/billing/redeem")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", voidCode))))
                .andExpect(status().isBadRequest());

        // 云扩容兑换两次，有效期应叠加约 730 天
        List<RedeemCode> cloudCodes = redeemCodeService.generateBatch(cloud.getId(), 2, "TEST-CLOUD", "test");
        mockMvc.perform(post("/api/billing/redeem")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", cloudCodes.get(0).getCode()))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/billing/redeem")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", cloudCodes.get(1).getCode()))))
                .andExpect(status().isOk());

        UserEntitlement ent = entitlementRepository.findByUserIdAndDeletedFalse(user.getId()).orElseThrow();
        assertTrue(ent.getCloudExpireAt().isAfter(LocalDateTime.now(ZoneOffset.UTC).plusDays(720)));
        assertEquals(5L * 1024 * 1024 * 1024, ent.getStorageQuotaBytes());
    }

    @Test
    void settleOrderIdempotent_noDuplicateCloudDaysOrLicense_andRefundRevokesAll() throws Exception {
        String email = randomEmail();
        registerAndLogin(email);
        User user = userRepository.findByEmail(email).orElseThrow();
        Product pro = productRepository.findByCodeAndDeletedFalse(FallbackProductSeedRunner.SKU_LIFETIME_PRO).orElseThrow();
        Product cloud = productRepository.findByCodeAndDeletedFalse(FallbackProductSeedRunner.SKU_CLOUD_1Y_5G).orElseThrow();

        // 1. 买断订单重复结算幂等，且金额不符拒绝
        Order proOrder = orderRepository.save(Order.builder()
                .orderNo("CT-TEST-PRO-" + System.nanoTime())
                .userId(user.getId())
                .productId(pro.getId())
                .productCodeSnapshot(pro.getCode())
                .amountCents(pro.getPriceCents())
                .channel(OrderChannel.VIBEPAY)
                .payStatus(PayStatus.PENDING)
                .build());
        assertThrows(BadRequestException.class,
                () -> orderService.settlePendingOrderByOrderNo(proOrder.getOrderNo(), "TRADE-BAD", 1L));

        OrderDto settled1 = orderService.settlePendingOrderByOrderNo(proOrder.getOrderNo(), "TRADE-1", pro.getPriceCents());
        OrderDto settled2 = orderService.settlePendingOrderByOrderNo(proOrder.getOrderNo(), "TRADE-1", pro.getPriceCents());
        assertEquals(PayStatus.PAID, settled1.payStatus());
        assertEquals(PayStatus.PAID, settled2.payStatus());
        List<License> licenses = licenseRepository.findByOrderIdAndDeletedFalse(proOrder.getId());
        assertEquals(1, licenses.size(), "重复结算不得签发多张 License");

        // 退款买断订单：取消 proLifetime 并吊销关联 License
        orderService.refundOrder(proOrder.getId(), "用户申请退款", true);
        assertFalse(entitlementRepository.findByUserIdAndDeletedFalse(user.getId()).orElseThrow().getProLifetime());
        assertEquals(LicenseStatus.REVOKED,
                licenseRepository.findByOrderIdAndDeletedFalse(proOrder.getId()).get(0).getLicenseStatus());

        // 2. 云扩容订单重复结算不叠加两次有效期；退款后回落免费配额
        Order cloudOrder = orderRepository.save(Order.builder()
                .orderNo("CT-TEST-CLOUD-" + System.nanoTime())
                .userId(user.getId())
                .productId(cloud.getId())
                .productCodeSnapshot(cloud.getCode())
                .amountCents(cloud.getPriceCents())
                .channel(OrderChannel.VIBEPAY)
                .payStatus(PayStatus.PENDING)
                .build());
        orderService.settlePendingOrderByOrderNo(cloudOrder.getOrderNo(), "TRADE-C1", cloud.getPriceCents());
        LocalDateTime expireAfterFirst = entitlementRepository.findByUserIdAndDeletedFalse(user.getId())
                .orElseThrow().getCloudExpireAt();
        orderService.settlePendingOrderByOrderNo(cloudOrder.getOrderNo(), "TRADE-C1", cloud.getPriceCents());
        LocalDateTime expireAfterSecond = entitlementRepository.findByUserIdAndDeletedFalse(user.getId())
                .orElseThrow().getCloudExpireAt();
        assertEquals(expireAfterFirst, expireAfterSecond, "重复结算不得叠加云有效期");

        orderService.refundOrder(cloudOrder.getId(), "云扩容退款", true);
        UserEntitlement afterRefund = entitlementRepository.findByUserIdAndDeletedFalse(user.getId()).orElseThrow();
        assertNull(afterRefund.getCloudExpireAt());
        assertNull(afterRefund.getStorageQuotaBytes());
        assertNotNull(afterRefund);
    }
}
