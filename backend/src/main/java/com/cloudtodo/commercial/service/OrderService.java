package com.cloudtodo.commercial.service;

import com.cloudtodo.audit.AuditService;
import com.cloudtodo.commercial.CommercialErrorCodes;
import com.cloudtodo.commercial.config.CommercialProperties;
import com.cloudtodo.commercial.dto.CreateOrderRequest;
import com.cloudtodo.commercial.dto.OrderCreatedDto;
import com.cloudtodo.commercial.dto.OrderDto;
import com.cloudtodo.commercial.dto.ProductDto;
import com.cloudtodo.commercial.entity.Order;
import com.cloudtodo.commercial.entity.OrderChannel;
import com.cloudtodo.commercial.entity.PayStatus;
import com.cloudtodo.commercial.entity.Product;
import com.cloudtodo.commercial.entity.ProductType;
import com.cloudtodo.commercial.entity.UserEntitlement;
import com.cloudtodo.commercial.payment.PaymentCreateResult;
import com.cloudtodo.commercial.payment.PaymentProvider;
import com.cloudtodo.commercial.payment.PaymentRefundResult;
import com.cloudtodo.commercial.payment.PaymentVerifyResult;
import com.cloudtodo.commercial.repository.OrderRepository;
import com.cloudtodo.commercial.repository.ProductRepository;
import com.cloudtodo.commercial.repository.UserEntitlementRepository;
import com.cloudtodo.exception.ApiException;
import com.cloudtodo.exception.BadRequestException;
import com.cloudtodo.exception.ConflictException;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 订单与发权服务。
 * 所有发权/退款操作均在事务内加悲观写锁并严格遵循状态机：
 * - 发权仅允许 PENDING -> PAID（重复回调幂等返回，不重复叠加有效期或多签 License）；
 * - 退款仅允许 PAID -> REFUNDED（先做渠道原路退款，成功后再回收权益并吊销关联 License）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private static final DateTimeFormatter ORDER_NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int DEFAULT_CLOUD_DAYS = 365;
    /** 订单号随机后缀基数（9 位），配合毫秒时间戳把唯一索引冲突概率压到可忽略 */
    private static final int ORDER_NO_RANDOM_BOUND = 1_000_000_000;

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final UserEntitlementRepository entitlementRepository;
    private final UserRepository userRepository;
    private final LicenseService licenseService;
    private final CommercialProperties properties;
    private final AuditService auditService;
    private final List<PaymentProvider> paymentProviders;

    @Transactional(readOnly = true)
    public List<ProductDto> listEnabledProducts() {
        return productRepository.findByEnabledTrueAndDeletedFalseOrderByPriceCentsAsc()
                .stream()
                .map(OrderService::toProductDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OrderDto> listUserOrders(String userId) {
        List<Order> orders = orderRepository.findByUserIdAndDeletedFalseOrderByCreateTimeDesc(userId);
        return toOrderDtos(orders);
    }

    /** 管理后台订单检索（下沉自 AdminOrderController，避免 Controller 直接依赖 Repository） */
    @Transactional(readOnly = true)
    public Page<OrderDto> searchOrders(String keyword, PayStatus payStatus, OrderChannel channel,
                                       int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        String kw = StringUtils.hasText(keyword) ? "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%" : null;
        Page<Order> result = orderRepository.search(kw, payStatus, channel, PageRequest.of(safePage, safeSize));
        List<OrderDto> items = toOrderDtos(result.getContent());
        return new org.springframework.data.domain.PageImpl<>(items, PageRequest.of(safePage, safeSize),
                result.getTotalElements());
    }

    /** C 端创建支付订单（当前仅开放 VibePay 线上通道，未启用时清晰提示 503）。 */
    @Transactional
    public OrderCreatedDto createUserOrder(String userId, CreateOrderRequest req) {
        OrderChannel channel = req.channel() == null ? OrderChannel.VIBEPAY : req.channel();
        if (channel != OrderChannel.VIBEPAY) {
            throw new BadRequestException("暂不支持该线上支付通道，请使用 VibePay 或兑换码核销");
        }
        PaymentProvider provider = findProvider(channel)
                .orElseThrow(() -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        CommercialErrorCodes.PAYMENT_UNAVAILABLE,
                        "VibePay 在线支付暂未启用，请使用兑换码核销或联系管理员"));
        Product product = productRepository.findByExternalIdAndDeletedFalse(req.productId())
                .filter(p -> Boolean.TRUE.equals(p.getEnabled()))
                .orElseThrow(() -> new NotFoundException("商品不存在或已下架"));

        // 下单幂等：短时间内同用户同商品的未支付订单直接复用（重新生成支付链接），避免连点堆单
        Optional<Order> reused = reuseRecentPendingOrder(userId, product);
        Order order = reused.orElseGet(() -> orderRepository.save(Order.builder()
                .orderNo(generateOrderNo())
                .userId(userId)
                .productId(product.getId())
                .productCodeSnapshot(product.getCode())
                .amountCents(product.getPriceCents())
                .channel(channel)
                .payStatus(PayStatus.PENDING)
                .build()));
        PaymentCreateResult payResult = provider.createPayment(order, product);
        log.info("创建支付订单 orderNo={} userId={} productCode={} amountCents={} reused={}",
                order.getOrderNo(), userId, product.getCode(), order.getAmountCents(), reused.isPresent());
        return new OrderCreatedDto(toOrderDto(order, product.getName()),
                payResult.payUrl(), payResult.qrContent(), payResult.channelTradeHint());
    }

    /** 处理 VibePay 异步回调：严格验签后按状态机幂等结算；非成功态返回 empty（网关无需重试） */
    @Transactional
    public Optional<OrderDto> handleVibePayWebhook(Map<String, String> params, String rawBody,
                                                   Map<String, String> headers) {
        PaymentProvider provider = findProvider(OrderChannel.VIBEPAY)
                .orElseThrow(() -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        CommercialErrorCodes.PAYMENT_UNAVAILABLE, "VibePay 支付通道未启用"));
        PaymentVerifyResult verified = provider.verifyWebhook(params, rawBody, headers);
        if (!verified.signatureValid()) {
            log.warn("VibePay 回调验签失败");
            throw new BadRequestException("支付回调签名校验失败");
        }
        if (!verified.tradePaid()) {
            log.info("VibePay 回调非成功态，忽略 orderNo={} tradeStatus={}",
                    verified.orderNo(), verified.tradeStatus());
            return Optional.empty();
        }
        if (!StringUtils.hasText(verified.orderNo())) {
            throw new BadRequestException("支付回调缺少商户订单号");
        }
        return Optional.of(settlePendingOrderByOrderNo(
                verified.orderNo(), verified.channelTradeNo(), verified.amountCents()));
    }

    /** 按订单号幂等结算（供支付回调/测试 Mock 调用）。 */
    @Transactional
    public OrderDto settlePendingOrderByOrderNo(String orderNo, String channelTradeNo, Long verifiedAmountCents) {
        Order order = orderRepository.findByOrderNoForUpdate(orderNo)
                .orElseThrow(() -> new NotFoundException("订单不存在: " + orderNo));
        return settleLockedOrder(order, channelTradeNo, verifiedAmountCents, null);
    }

    /** 按订单外部 ID 补单结算（供管理后台手动补单调用）。 */
    @Transactional
    public OrderDto settlePendingOrderById(String orderExternalId, String channelTradeNo, String remark) {
        Order order = orderRepository.findByExternalIdForUpdate(orderExternalId)
                .orElseThrow(() -> new NotFoundException("订单不存在: " + orderExternalId));
        OrderDto result = settleLockedOrder(order, channelTradeNo, null, remark);
        auditService.record("ORDER_MARK_PAID", "ORDER", orderExternalId,
                "orderNo=" + order.getOrderNo() + ", amountCents=" + order.getAmountCents()
                        + (StringUtils.hasText(remark) ? ", remark=" + remark : ""));
        return result;
    }

    /** 创建并立即结算兑换码订单（由 RedeemCodeService 在同一事务内调用）。 */
    @Transactional
    public OrderDto createRedeemOrderAndGrant(String userId, Product product, String redeemCode) {
        Order order = orderRepository.save(Order.builder()
                .orderNo(generateOrderNo())
                .userId(userId)
                .productId(product.getId())
                .productCodeSnapshot(product.getCode())
                .amountCents(0L)
                .channel(OrderChannel.REDEEM)
                .channelTradeNo(redeemCode)
                .payStatus(PayStatus.PENDING)
                .remark("兑换码核销: " + redeemCode)
                .build());
        return settleLockedOrder(order, redeemCode, null, null);
    }

    /** 管理后台创建手动补单并立即发权。 */
    @Transactional
    public OrderDto createManualOrderAndGrant(String userId, String productId, Long amountCents, String remark) {
        userRepository.findByExternalId(userId)
                .orElseThrow(() -> new NotFoundException("用户不存在: " + userId));
        Product product = productRepository.findByExternalIdAndDeletedFalse(productId)
                .orElseThrow(() -> new NotFoundException("商品不存在: " + productId));
        long actualAmount = amountCents == null ? product.getPriceCents() : amountCents;
        if (actualAmount < 0) {
            throw new BadRequestException("订单金额不能为负数");
        }
        Order order = orderRepository.save(Order.builder()
                .orderNo(generateOrderNo())
                .userId(userId)
                .productId(product.getId())
                .productCodeSnapshot(product.getCode())
                .amountCents(actualAmount)
                .channel(OrderChannel.MANUAL)
                .payStatus(PayStatus.PENDING)
                .remark(remark)
                .build());
        OrderDto result = settleLockedOrder(order, "MANUAL-" + order.getOrderNo(), null, remark);
        auditService.record("ORDER_MANUAL_CREATE", "ORDER", order.getId(),
                "orderNo=" + order.getOrderNo() + ", userId=" + userId
                        + ", productCode=" + product.getCode() + ", amountCents=" + actualAmount
                        + (StringUtils.hasText(remark) ? ", remark=" + remark : ""));
        return result;
    }

    /**
     * 管理后台发起退款：同一事务内更新 REFUNDED、回收权益并吊销关联 License。
     *
     * @param offlineRefund true 表示已线下退款（微信/银行转账等），跳过渠道在线退款
     */
    @Transactional
    public OrderDto refundOrder(String orderExternalId, String remark, boolean offlineRefund) {
        Order order = orderRepository.findByExternalIdForUpdate(orderExternalId)
                .orElseThrow(() -> new NotFoundException("订单不存在: " + orderExternalId));
        if (order.getPayStatus() == PayStatus.REFUNDED) {
            throw new ConflictException("该订单已退款，请勿重复操作");
        }
        if (order.getPayStatus() != PayStatus.PAID) {
            throw new BadRequestException("仅已支付订单支持退款，当前状态: " + order.getPayStatus());
        }
        String productId = order.getProductId();
        String userId = order.getUserId();
        // SKU 可能已下架/软删，历史订单仍需可退款
        Product product = productRepository.findByExternalId(productId)
                .orElseThrow(() -> new NotFoundException("关联商品不存在: " + productId));
        UserEntitlement ent = entitlementRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException("用户权益记录不存在: " + userId));

        String refundTrace = refundThroughChannel(order, remark, offlineRefund);

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        order.setPayStatus(PayStatus.REFUNDED);
        order.setRefundedAt(now);
        if (StringUtils.hasText(remark)) {
            order.setRemark(appendRemark(order.getRemark(), "退款: " + remark.trim()));
        }
        order = orderRepository.save(order);

        if (product.getProductType() == ProductType.LICENSE) {
            licenseService.revokeByOrderId(order.getId());
            if (orderRepository.countOtherPaidLicenseOrders(order.getUserId(), order.getId()) == 0) {
                ent.setProLifetime(false);
                ent.setProActivatedAt(null);
                entitlementRepository.save(ent);
            }
        } else if (product.getProductType() == ProductType.CLOUD_SUB) {
            if (ent.getCloudExpireAt() != null) {
                int days = product.getDurationDays() == null ? DEFAULT_CLOUD_DAYS : product.getDurationDays();
                LocalDateTime newExpire = ent.getCloudExpireAt().minusDays(days);
                if (!newExpire.isAfter(now)) {
                    ent.setCloudExpireAt(null);
                    ent.setStorageQuotaBytes(null);
                } else {
                    ent.setCloudExpireAt(newExpire);
                    // 配额必须随退款重算：否则退掉高配额套餐后仍能占用原配额
                    ent.setStorageQuotaBytes(recalculateCloudQuota(userId, order.getId()));
                }
                entitlementRepository.save(ent);
            }
        }
        auditService.record("ORDER_REFUND", "ORDER", order.getId(),
                "orderNo=" + order.getOrderNo() + ", userId=" + order.getUserId()
                        + ", productCode=" + product.getCode() + ", amountCents=" + order.getAmountCents()
                        + ", " + refundTrace
                        + (StringUtils.hasText(remark) ? ", remark=" + remark.trim() : ""));
        log.info("订单退款完成并联动回收权益 orderNo={} userId={} productCode={} trace={}",
                order.getOrderNo(), order.getUserId(), product.getCode(), refundTrace);
        return toOrderDto(order, product.getName());
    }

    private OrderDto settleLockedOrder(Order order, String channelTradeNo, Long verifiedAmountCents, String remark) {
        String productId = order.getProductId();
        String userId = order.getUserId();
        Product product = productRepository.findByExternalId(productId)
                .orElseThrow(() -> new NotFoundException("关联商品不存在: " + productId));
        if (order.getPayStatus() == PayStatus.PAID) {
            log.info("订单已支付，幂等跳过发权 orderNo={}", order.getOrderNo());
            return toOrderDto(order, product.getName());
        }
        if (order.getPayStatus() != PayStatus.PENDING) {
            throw new ConflictException("订单状态不允许支付结算: " + order.getPayStatus());
        }
        if (verifiedAmountCents != null && !verifiedAmountCents.equals(order.getAmountCents())) {
            log.warn("支付回调金额不一致 orderNo={} expected={} actual={}",
                    order.getOrderNo(), order.getAmountCents(), verifiedAmountCents);
            throw new BadRequestException("支付金额与订单金额不一致");
        }

        UserEntitlement ent = entitlementRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException("用户权益记录不存在: " + userId));

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        order.setPayStatus(PayStatus.PAID);
        order.setPaidAt(now);
        if (StringUtils.hasText(channelTradeNo)) {
            order.setChannelTradeNo(channelTradeNo);
        }
        if (StringUtils.hasText(remark)) {
            order.setRemark(appendRemark(order.getRemark(), remark.trim()));
        }
        order = orderRepository.save(order);

        if (product.getProductType() == ProductType.LICENSE) {
            ent.setProLifetime(true);
            if (ent.getProActivatedAt() == null) {
                ent.setProActivatedAt(now);
            }
            entitlementRepository.save(ent);
            licenseService.issueForOrder(order.getUserId(), order.getId());
        } else if (product.getProductType() == ProductType.CLOUD_SUB) {
            int days = product.getDurationDays() == null ? DEFAULT_CLOUD_DAYS : product.getDurationDays();
            boolean active = ent.getCloudExpireAt() != null && ent.getCloudExpireAt().isAfter(now);
            LocalDateTime base = active ? ent.getCloudExpireAt() : now;
            ent.setCloudExpireAt(base.plusDays(days));
            long targetQuota = product.getStorageQuotaBytes() == null ? 0L : product.getStorageQuotaBytes();
            if (active && ent.getStorageQuotaBytes() != null) {
                targetQuota = Math.max(targetQuota, ent.getStorageQuotaBytes());
            }
            ent.setStorageQuotaBytes(targetQuota > 0 ? targetQuota : null);
            entitlementRepository.save(ent);
        }
        log.info("订单支付结算并发权完成 orderNo={} userId={} productCode={}",
                order.getOrderNo(), userId, product.getCode());
        return toOrderDto(order, product.getName());
    }

    /** 走渠道原路退款；返回可写入审计的追溯信息，失败则抛异常回滚整笔退款 */
    private String refundThroughChannel(Order order, String remark, boolean offlineRefund) {
        if (offlineRefund) {
            return "refundMode=OFFLINE";
        }
        Optional<PaymentProvider> providerOpt = findProvider(order.getChannel());
        if (providerOpt.isEmpty()) {
            // 兑换码/手动补单等通道本就没有线上资金流，按其语义视为线下处理
            return "refundMode=OFFLINE(no-provider channel=" + order.getChannel() + ")";
        }
        PaymentRefundResult result = providerOpt.get().refund(order, order.getAmountCents(), remark);
        if (!result.supported()) {
            throw new ApiException(HttpStatus.CONFLICT, CommercialErrorCodes.PAYMENT_REFUND_UNSUPPORTED,
                    "该支付渠道不支持在线原路退款：请先线下退款，再以 offline=true 重新提交");
        }
        if (!result.success()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, CommercialErrorCodes.PAYMENT_REFUND_FAILED,
                    "支付渠道退款失败，订单状态未变更，可重试：" + result.message());
        }
        return "refundMode=ONLINE, channelRefundNo=" + result.channelRefundNo();
    }

    /** 退款后按剩余有效云扩容订单重算配额；无剩余订单返回 null（回落免费配额） */
    private Long recalculateCloudQuota(String userId, String excludeOrderId) {
        List<Order> others = orderRepository.findOtherPaidCloudOrders(userId, excludeOrderId);
        if (others.isEmpty()) {
            return null;
        }
        List<String> productIds = others.stream().map(Order::getProductId).distinct().toList();
        long max = 0L;
        for (Product p : productRepository.findByExternalIdInAndDeletedFalse(productIds)) {
            if (p.getStorageQuotaBytes() != null) {
                max = Math.max(max, p.getStorageQuotaBytes());
            }
        }
        return max > 0 ? max : null;
    }

    public List<OrderDto> toOrderDtos(List<Order> orders) {
        if (orders.isEmpty()) {
            return List.of();
        }
        List<String> productIds = orders.stream().map(Order::getProductId).distinct().toList();
        Map<String, String> nameMap = productRepository.findByExternalIdInAndDeletedFalse(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Product::getName, (a, b) -> a));
        return orders.stream()
                .map(o -> toOrderDto(o, nameMap.getOrDefault(o.getProductId(), o.getProductCodeSnapshot())))
                .toList();
    }

    public static ProductDto toProductDto(Product p) {
        return new ProductDto(
                p.getId(),
                p.getCode(),
                p.getName(),
                p.getDescription(),
                p.getProductType(),
                p.getPriceCents(),
                p.getDurationDays(),
                p.getStorageQuotaBytes(),
                p.getEnabled()
        );
    }

    public static OrderDto toOrderDto(Order o, String productName) {
        return new OrderDto(
                o.getId(),
                o.getOrderNo(),
                o.getUserId(),
                o.getProductId(),
                o.getProductCodeSnapshot(),
                productName,
                o.getAmountCents(),
                o.getChannel(),
                o.getChannelTradeNo(),
                o.getPayStatus(),
                toInstant(o.getCreateTime()),
                toInstant(o.getPaidAt()),
                toInstant(o.getRefundedAt()),
                o.getRemark()
        );
    }

    private Optional<PaymentProvider> findProvider(OrderChannel channel) {
        return paymentProviders.stream()
                .filter(p -> p.channel() == channel)
                .findFirst();
    }

    /** 复用幂等窗口内的待支付订单（同用户 + 同商品） */
    private Optional<Order> reuseRecentPendingOrder(String userId, Product product) {
        long windowMinutes = properties.getCommercial().getPendingOrderReuseMinutes();
        if (windowMinutes <= 0) {
            return Optional.empty();
        }
        return orderRepository.findFirstByUserIdAndProductIdAndPayStatusAndDeletedFalseOrderByCreateTimeDesc(
                        userId, product.getId(), PayStatus.PENDING)
                .filter(o -> o.getCreateTime() != null
                        && o.getCreateTime().isAfter(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(windowMinutes)));
    }

    private String generateOrderNo() {
        String ts = ORDER_NO_FMT.format(LocalDateTime.now(ZoneOffset.UTC));
        int rand = SECURE_RANDOM.nextInt(ORDER_NO_RANDOM_BOUND);
        return String.format("CT%s%09d", ts, rand);
    }

    private static String appendRemark(String existing, String addition) {
        String combined = StringUtils.hasText(existing) ? existing + " | " + addition : addition;
        return combined.length() > 512 ? combined.substring(0, 512) : combined;
    }

    private static Instant toInstant(LocalDateTime v) {
        return v == null ? null : v.toInstant(ZoneOffset.UTC);
    }
}
