package com.cloudtodo;

import com.cloudtodo.commercial.config.FallbackProductSeedRunner;
import com.cloudtodo.commercial.dto.CreateOrderRequest;
import com.cloudtodo.commercial.dto.OrderCreatedDto;
import com.cloudtodo.commercial.entity.Order;
import com.cloudtodo.commercial.entity.OrderChannel;
import com.cloudtodo.commercial.entity.Product;
import com.cloudtodo.commercial.payment.PaymentCreateResult;
import com.cloudtodo.commercial.payment.PaymentProvider;
import com.cloudtodo.commercial.payment.PaymentVerifyResult;
import com.cloudtodo.commercial.repository.OrderRepository;
import com.cloudtodo.commercial.repository.ProductRepository;
import com.cloudtodo.commercial.service.OrderService;
import com.cloudtodo.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 下单幂等：幂等窗口内重复下单必须复用同一笔待支付订单，只重新生成支付链接。
 * 用内存桩通道替代真实 VibePay（生产环境由 VIBEPAY_ENABLED 条件装配）。
 */
@Import(OrderIdempotencyTest.StubProviderConfig.class)
class OrderIdempotencyTest extends ApiTestBase {

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ProductRepository productRepository;

    @TestConfiguration
    static class StubProviderConfig {
        @Bean
        PaymentProvider stubVibePayProvider() {
            return new PaymentProvider() {
                @Override
                public OrderChannel channel() {
                    return OrderChannel.VIBEPAY;
                }

                @Override
                public PaymentCreateResult createPayment(Order order, Product product) {
                    return new PaymentCreateResult("https://pay.example.com/" + order.getOrderNo(), null, "stub");
                }

                @Override
                public PaymentVerifyResult verifyWebhook(Map<String, String> params, String rawBody,
                                                         Map<String, String> headers) {
                    return new PaymentVerifyResult(false, false, null, null, null, null);
                }
            };
        }
    }

    @Test
    void createUserOrderTwiceReusesPendingOrder() throws Exception {
        String email = randomEmail();
        registerAndLogin(email);
        User user = userRepository.findByEmail(email).orElseThrow();
        Product pro = productRepository.findByCodeAndDeletedFalse(FallbackProductSeedRunner.SKU_LIFETIME_PRO).orElseThrow();

        OrderCreatedDto first = orderService.createUserOrder(user.getId(), new CreateOrderRequest(pro.getId(), null));
        OrderCreatedDto second = orderService.createUserOrder(user.getId(), new CreateOrderRequest(pro.getId(), null));

        assertEquals(first.order().orderNo(), second.order().orderNo(), "幂等窗口内应复用同一笔待支付订单");
        assertTrue(second.payUrl().contains(first.order().orderNo()), "复用时应重新生成支付链接");

        List<Order> orders = orderRepository.findByUserIdAndDeletedFalseOrderByCreateTimeDesc(user.getId());
        assertEquals(1, orders.size(), "不应产生多笔待支付订单");
    }
}
