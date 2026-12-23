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

/** 兑换码实体（支持爱发电/面包多发卡兜底核销）。 */
@Entity
@Table(name = "redeem_codes", indexes = {
        @Index(name = "ux_redeem_codes_code", columnList = "code", unique = true),
        @Index(name = "idx_redeem_codes_batch_no", columnList = "batch_no"),
        @Index(name = "idx_redeem_codes_status", columnList = "redeem_status")
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class RedeemCode extends BaseEntity {

    @Column(name = "code", nullable = false, unique = true, length = 64)
    private String code;

    @Column(name = "product_id", nullable = false, length = 50)
    private String productId;

    @Column(name = "batch_no", nullable = false, length = 64)
    private String batchNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "redeem_status", nullable = false, length = 32)
    private RedeemStatus redeemStatus;

    @Column(name = "used_by_user_id", length = 50)
    private String usedByUserId;

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    @Column(name = "remark", length = 512)
    private String remark;
}
