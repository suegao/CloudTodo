package com.cloudtodo.commercial;

/** 商业化与账号停用机器可读错误码。 */
public final class CommercialErrorCodes {
    public static final String PRO_REQUIRED = "PRO_REQUIRED";
    public static final String STORAGE_QUOTA_EXCEEDED = "STORAGE_QUOTA_EXCEEDED";
    public static final String ACCOUNT_DISABLED = "ACCOUNT_DISABLED";
    public static final String PAYMENT_UNAVAILABLE = "PAYMENT_UNAVAILABLE";
    /** 渠道不支持在线退款，需显式声明线下退款 */
    public static final String PAYMENT_REFUND_UNSUPPORTED = "PAYMENT_REFUND_UNSUPPORTED";
    /** 渠道在线退款失败（订单状态保持不变，可重试） */
    public static final String PAYMENT_REFUND_FAILED = "PAYMENT_REFUND_FAILED";

    private CommercialErrorCodes() {
    }
}
