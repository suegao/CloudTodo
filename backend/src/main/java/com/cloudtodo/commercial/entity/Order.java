package com.cloudtodo.commercial.entity;

import com.cloudtodo.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

/** 订单实体（user_id / product_id 均存对外 UUID）。 */
@Entity
@Table(name = "orders", indexes = {
        @Index(name = "ux_orders_order_no", columnList = "order_no", unique = true),
        @Index(name = "idx_orders_user_id", columnList = "user_id, create_time"),
        @Index(name = "idx_orders_pay_status", columnList = "pay_status, create_time"),
        @Index(name = "idx_orders_channel_trade_no", columnList = "channel_trade_no")
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class Order extends BaseEntity {

    @Column(name = "order_no", nullable = false, unique = true, length = 64)
    private String orderNo;

    @Column(name = "user_id", nullable = false, length = 50)
    private String userId;

    @Column(name = "product_id", nullable = false, length = 50)
    private String productId;

    @Column(name = "product_code_snapshot", nullable = false, length = 64)
    private String productCodeSnapshot;

    /** 实付金额（分） */
    @Column(name = "amount_cents", nullable = false)
    private Long amountCents;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 32)
    private OrderChannel channel;

    /** 第三方支付流水号或兑换码 */
    @Column(name = "channel_trade_no", length = 128)
    private String channelTradeNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "pay_status", nullable = false, length = 32)
    private PayStatus payStatus;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "refunded_at")
    private LocalDateTime refundedAt;

    @Column(name = "remark", length = 512)
    private String remark;
}
