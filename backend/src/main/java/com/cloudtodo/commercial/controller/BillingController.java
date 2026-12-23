package com.cloudtodo.commercial.controller;

import com.cloudtodo.commercial.dto.CreateOrderRequest;
import com.cloudtodo.commercial.dto.EntitlementDto;
import com.cloudtodo.commercial.dto.OrderCreatedDto;
import com.cloudtodo.commercial.dto.OrderDto;
import com.cloudtodo.commercial.dto.ProductDto;
import com.cloudtodo.commercial.dto.RedeemRequest;
import com.cloudtodo.commercial.dto.RedeemResultDto;
import com.cloudtodo.commercial.service.EntitlementService;
import com.cloudtodo.commercial.service.OrderService;
import com.cloudtodo.commercial.service.RedeemCodeService;
import com.cloudtodo.util.CurrentUserService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** C 端商业化接口：权益查询、商品列表、下单、兑换码核销与 VibePay 异步回调。 */
@Slf4j
@Tag(name = "会员与订单")
@RestController
@RequestMapping("/api/billing")
@RequiredArgsConstructor
public class BillingController {

    private final EntitlementService entitlementService;
    private final OrderService orderService;
    private final RedeemCodeService redeemCodeService;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;

    @Operation(summary = "查询当前用户权益、存储用量与 License")
    @GetMapping("/entitlement")
    public EntitlementDto entitlement() {
        return entitlementService.getMyEntitlement(currentUserService.getId());
    }

    @Operation(summary = "查询在售商品列表")
    @GetMapping("/products")
    public List<ProductDto> products() {
        return orderService.listEnabledProducts();
    }

    @Operation(summary = "查询我的订单记录")
    @GetMapping("/orders")
    public List<OrderDto> orders() {
        return orderService.listUserOrders(currentUserService.getId());
    }

    @Operation(summary = "创建支付订单")
    @PostMapping("/orders")
    public ResponseEntity<OrderCreatedDto> createOrder(@Valid @RequestBody CreateOrderRequest req) {
        return ResponseEntity.ok(orderService.createUserOrder(currentUserService.getId(), req));
    }

    @Operation(summary = "核销兑换码")
    @PostMapping("/redeem")
    public ResponseEntity<RedeemResultDto> redeem(@Valid @RequestBody RedeemRequest req) {
        return ResponseEntity.ok(redeemCodeService.redeem(currentUserService.getId(), req.code()));
    }

    @Operation(summary = "VibePay 异步支付通知回调（免登录，严格验签）")
    @PostMapping("/webhook/vibepay")
    public ResponseEntity<String> vibePayWebhook(
            @RequestHeader Map<String, String> headers,
            HttpServletRequest request) {
        // 回调失败统一返回 200 + "failure"：既让支付网关按协议重试，也避免异常解析器与 text/plain 产生 406
        try {
            Map<String, String> params = new LinkedHashMap<>();
            request.getParameterMap().forEach((k, v) -> {
                if (v != null && v.length > 0) {
                    params.put(k, v[0]);
                }
            });
            String rawBody = null;
            if (params.isEmpty()) {
                try (InputStream in = request.getInputStream()) {
                    rawBody = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
                String contentType = request.getContentType();
                if (rawBody != null && !rawBody.isBlank()
                        && contentType != null && contentType.toLowerCase().contains("json")) {
                    try {
                        Map<String, Object> parsed = objectMapper.readValue(rawBody, new TypeReference<>() {});
                        parsed.forEach((k, v) -> params.put(k, v == null ? null : String.valueOf(v)));
                    } catch (Exception e) {
                        log.warn("VibePay JSON 回调体解析失败: {}", e.getMessage());
                    }
                }
            }
            orderService.handleVibePayWebhook(params, rawBody, headers);
            return ResponseEntity.ok("success");
        } catch (Exception e) {
            log.warn("VibePay 回调处理失败，返回 failure 交由网关重试: {}", e.getMessage());
            return ResponseEntity.ok("failure");
        }
    }
}
