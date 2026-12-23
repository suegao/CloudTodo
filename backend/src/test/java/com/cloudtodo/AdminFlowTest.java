package com.cloudtodo;

import com.cloudtodo.audit.AuditLog;
import com.cloudtodo.audit.AuditLogRepository;
import com.cloudtodo.admin.entity.AdminRole;
import com.cloudtodo.admin.entity.AdminUser;
import com.cloudtodo.admin.repository.AdminUserRepository;
import com.cloudtodo.commercial.config.FallbackProductSeedRunner;
import com.cloudtodo.commercial.entity.Product;
import com.cloudtodo.commercial.repository.ProductRepository;
import com.cloudtodo.entity.User;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 管理后台接口与双端 JWT 隔离测试。 */
class AdminFlowTest extends ApiTestBase {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    private String loginAdmin() throws Exception {
        return loginAs("admin", "AdminTest123!");
    }

    private String loginAs(String username, String password) throws Exception {
        String body = mockMvc.perform(post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body).get("token").asText();
    }

    /** 运维角色只能读与低频运营动作，资金/发权类操作必须 403 */    @Test
    void opsRoleCannotTouchMoneyOrEntitlements() throws Exception {
        if (adminUserRepository.findByUsernameAndDeletedFalse("ops-tester").isEmpty()) {
            adminUserRepository.save(AdminUser.builder()
                    .username("ops-tester")
                    .passwordHash(passwordEncoder.encode("OpsTest123!"))
                    .displayName("运维测试")
                    .role(AdminRole.OPS)
                    .build());
        }
        String opsToken = loginAs("ops-tester", "OpsTest123!");

        // 只读接口放行
        mockMvc.perform(get("/api/admin/orders").header("Authorization", "Bearer " + opsToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + opsToken))
                .andExpect(status().isOk());

        // 资金类动作被拒
        mockMvc.perform(post("/api/admin/orders/any-id/refund")
                        .header("Authorization", "Bearer " + opsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"越权退款\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/users/any-id/entitlement")
                        .header("Authorization", "Bearer " + opsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"proLifetime\":true}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/redeem-codes/batch")
                        .header("Authorization", "Bearer " + opsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":\"any\",\"count\":1}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void jwtIsolationBetweenAdminAndCUser() throws Exception {
        String userToken = registerAndLogin();
        String adminToken = loginAdmin();

        // C 端 JWT 不能访问管理后台
        mockMvc.perform(get("/api/admin/dashboard/overview")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isUnauthorized());

        // 管理后台 JWT 不能访问 C 端业务 / 计费 / MCP 接口
        mockMvc.perform(get("/api/tasks").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/billing/entitlement").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/mcp")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void capabilitiesAndDashboardAndFullCrudOperations() throws Exception {
        String adminToken = loginAdmin();
        String email = randomEmail();
        String userToken = registerAndLogin(email);
        User user = userRepository.findByEmail(email).orElseThrow();
        Product pro = productRepository.findByCodeAndDeletedFalse(FallbackProductSeedRunner.SKU_LIFETIME_PRO).orElseThrow();

        // capabilities 返回 SaaS 全量 5 菜单
        mockMvc.perform(get("/api/admin/capabilities").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deployMode").value("saas"))
                .andExpect(jsonPath("$.menus.length()").value(5));

        // 概览看板
        mockMvc.perform(get("/api/admin/dashboard/overview").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deployMode").value("saas"))
                .andExpect(jsonPath("$.totalUsers").isNumber());

        // 用户列表与手工调权
        mockMvc.perform(get("/api/admin/users")
                        .param("keyword", email)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].email").value(email));

        mockMvc.perform(put("/api/admin/users/" + user.getId() + "/entitlement")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "proLifetime", true,
                                "issueLicenseIfPro", true,
                                "extendCloudDays", 30))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proLifetime").value(true))
                .andExpect(jsonPath("$.cloudActive").value(true));

        // 停用再启用用户
        mockMvc.perform(put("/api/admin/users/" + user.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        mockMvc.perform(get("/api/tasks").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
        mockMvc.perform(put("/api/admin/users/" + user.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));

        // 手动补单与退款联动
        String orderBody = mockMvc.perform(post("/api/admin/orders/manual")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", user.getId(),
                                "productId", pro.getId(),
                                "amountCents", 9900,
                                "remark", "测试补单"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payStatus").value("PAID"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String orderId = objectMapper.readTree(orderBody).get("id").asText();

        mockMvc.perform(post("/api/admin/orders/" + orderId + "/refund")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"测试退款\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payStatus").value("REFUNDED"));
        mockMvc.perform(post("/api/admin/orders/" + orderId + "/refund")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"重复退款\"}"))
                .andExpect(status().isConflict());

        // 退款必须留审计痕迹（谁、对哪个订单、金额多少）
        java.util.List<AuditLog> refundAudits = auditLogRepository
                .findByTargetTypeAndTargetIdAndDeletedFalseOrderByCreateTimeDesc("ORDER", orderId);
        org.junit.jupiter.api.Assertions.assertTrue(
                refundAudits.stream().anyMatch(a -> "ORDER_REFUND".equals(a.getAction())),
                "退款未写入审计流水");
        org.junit.jupiter.api.Assertions.assertEquals("ADMIN", refundAudits.get(0).getActorType(),
                "审计应记录管理员为操作者");

        // 商品创建与更新
        String prodBody = mockMvc.perform(post("/api/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "CLOUD_TEST_10G",
                                "name", "测试云空间 10GB",
                                "productType", "CLOUD_SUB",
                                "priceCents", 8900,
                                "durationDays", 365,
                                "storageQuotaBytes", 10737418240L,
                                "enabled", true))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String prodId = objectMapper.readTree(prodBody).get("id").asText();

        // 批量生成兑换码与作废
        String codesBody = mockMvc.perform(post("/api/admin/redeem-codes/batch")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "productId", prodId, "count", 2, "batchNo", "ADMIN-BATCH-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String codeId = objectMapper.readTree(codesBody).get(0).get("id").asText();
        mockMvc.perform(post("/api/admin/redeem-codes/" + codeId + "/void")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.redeemStatus").value("VOID"));

        // License 列表查询
        JsonNode licList = objectMapper.readTree(mockMvc.perform(get("/api/admin/licenses")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        if (licList.get("items").size() > 0) {
            String licId = licList.get("items").get(0).get("id").asText();
            mockMvc.perform(post("/api/admin/licenses/" + licId + "/unbind")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk());
            mockMvc.perform(post("/api/admin/licenses/" + licId + "/revoke")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.licenseStatus").value("REVOKED"));
        }
    }

    /** 登录后必须下发 HttpOnly + SameSite=Strict Cookie，且仅凭 Cookie 也能通过鉴权 */
    @Test
    void loginSetsHttpOnlyCookieAndCookieAuthWorks() throws Exception {
        jakarta.servlet.http.Cookie sessionCookie = mockMvc.perform(post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "admin", "password", "AdminTest123!"))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .cookie().exists("ct_admin_token"))
                .andReturn().getResponse().getCookie("ct_admin_token");
        org.junit.jupiter.api.Assertions.assertNotNull(sessionCookie);
        org.junit.jupiter.api.Assertions.assertTrue(sessionCookie.isHttpOnly(), "会话 Cookie 必须是 HttpOnly");
        org.junit.jupiter.api.Assertions.assertTrue(
                sessionCookie.getAttribute("SameSite") != null, "会话 Cookie 必须声明 SameSite 属性");

        mockMvc.perform(get("/api/admin/auth/me").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"));

        // 未携带任何凭据仍应 401
        mockMvc.perform(get("/api/admin/auth/me")).andExpect(status().isUnauthorized());
    }
}
