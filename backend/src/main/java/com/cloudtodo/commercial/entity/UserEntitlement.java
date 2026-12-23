package com.cloudtodo.commercial.entity;

import com.cloudtodo.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

/** 用户权益快照实体（每个用户唯一一条，注册时同一事务初始化）。 */
@Entity
@Table(name = "user_entitlements", indexes = {
        @Index(name = "ux_user_entitlements_user_id", columnList = "user_id", unique = true)
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class UserEntitlement extends BaseEntity {

    @Column(name = "user_id", nullable = false, unique = true, length = 50)
    private String userId;

    @Column(name = "pro_lifetime", nullable = false)
    @lombok.Builder.Default
    private Boolean proLifetime = false;

    @Column(name = "pro_activated_at")
    private LocalDateTime proActivatedAt;

    @Column(name = "cloud_expire_at")
    private LocalDateTime cloudExpireAt;

    /** 官方云扩容配额（字节）；到期或为空时回落至系统免费配额 */
    @Column(name = "storage_quota_bytes")
    private Long storageQuotaBytes;
}
