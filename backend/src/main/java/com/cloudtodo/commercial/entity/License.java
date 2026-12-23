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

/** 买断授权码实体（预留自部署激活）。 */
@Entity
@Table(name = "licenses", indexes = {
        @Index(name = "ux_licenses_license_key", columnList = "license_key", unique = true),
        @Index(name = "idx_licenses_user_id", columnList = "user_id"),
        @Index(name = "idx_licenses_order_id", columnList = "order_id")
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class License extends BaseEntity {

    @Column(name = "license_key", nullable = false, unique = true, length = 64)
    private String licenseKey;

    @Column(name = "user_id", nullable = false, length = 50)
    private String userId;

    @Column(name = "order_id", length = 50)
    private String orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "license_status", nullable = false, length = 32)
    private LicenseStatus licenseStatus;

    @Column(name = "bound_instance_id", length = 128)
    private String boundInstanceId;

    @Column(name = "last_rebind_at")
    private LocalDateTime lastRebindAt;
}
