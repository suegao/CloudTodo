package com.cloudtodo.commercial.payment;

/** 支付下单返回结果 */
public record PaymentCreateResult(
        String payUrl,
        String qrContent,
        String channelTradeHint
) {
}
