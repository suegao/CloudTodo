package com.cloudtodo.commercial.payment;

/**
 * 支付渠道退款结果。
 *
 * @param supported       渠道是否支持在线退款（如纯线下通道返回 false）
 * @param success         在线退款是否成功
 * @param channelRefundNo 渠道退款流水号（成功时可能为空）
 * @param message         失败原因或渠道返回描述
 */
public record PaymentRefundResult(
        boolean supported,
        boolean success,
        String channelRefundNo,
        String message
) {

    /** 渠道不支持在线退款，调用方需走「线下退款登记」 */
    public static PaymentRefundResult unsupported() {
        return new PaymentRefundResult(false, false, null, "该支付渠道不支持在线退款");
    }

    public static PaymentRefundResult success(String channelRefundNo) {
        return new PaymentRefundResult(true, true, channelRefundNo, null);
    }

    public static PaymentRefundResult failed(String message) {
        return new PaymentRefundResult(true, false, null, message);
    }
}
