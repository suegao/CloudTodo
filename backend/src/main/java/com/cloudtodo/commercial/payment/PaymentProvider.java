package com.cloudtodo.commercial.payment;

import com.cloudtodo.commercial.entity.Order;
import com.cloudtodo.commercial.entity.OrderChannel;
import com.cloudtodo.commercial.entity.Product;

import java.util.Map;

/** 支付渠道抽象接口，后续可无缝新增微信官方直连或 Stripe 实现。 */
public interface PaymentProvider {

    OrderChannel channel();

    PaymentCreateResult createPayment(Order order, Product product);

    PaymentVerifyResult verifyWebhook(Map<String, String> params, String rawBody, Map<String, String> headers);

    /**
     * 原路退款。默认实现表示该渠道不支持在线退款（如兑换码/手动补单），
     * 调用方据此走「线下退款登记」流程，避免把「只改库不退钱」当成已完成退款。
     */
    default PaymentRefundResult refund(Order order, long amountCents, String reason) {
        return PaymentRefundResult.unsupported();
    }
}
