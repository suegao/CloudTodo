package com.cloudtodo.commercial.entity;

/** 订单支付状态（状态机：PENDING -> PAID -> REFUNDED；PENDING -> CLOSED）。 */
public enum PayStatus {
    PENDING,
    PAID,
    REFUNDED,
    CLOSED
}
