package com.cloudtodo.commercial.payment;

/** 异步回调验签与解析结果 */
public record PaymentVerifyResult(
        boolean signatureValid,
        boolean tradePaid,
        String orderNo,
        String channelTradeNo,
        Long amountCents,
        String tradeStatus
) {
}
