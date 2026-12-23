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

/** 商品 / SKU 实体。 */
@Entity
@Table(name = "products", indexes = {
        @Index(name = "ux_products_code", columnList = "code", unique = true)
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class Product extends BaseEntity {

    @Column(name = "code", nullable = false, unique = true, length = 64)
    private String code;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "description", length = 512)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "product_type", nullable = false, length = 32)
    private ProductType productType;

    /** 单价（分） */
    @Column(name = "price_cents", nullable = false)
    private Long priceCents;

    /** 有效天数（永久买断为 null） */
    @Column(name = "duration_days")
    private Integer durationDays;

    /** 云附件总配额（字节，仅 CLOUD_SUB 使用，可空） */
    @Column(name = "storage_quota_bytes")
    private Long storageQuotaBytes;

    @Column(name = "enabled", nullable = false)
    @lombok.Builder.Default
    private Boolean enabled = true;
}
