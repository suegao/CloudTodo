package com.cloudtodo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.UUID;

/**
 * 实体公共基类：UUID 主键 + 软删除标记 + 审计字段。
 *
 * 审计字段由 JPA Auditing 自动填充（见 config/JpaAuditConfig）：
 * - createdAt/updatedAt：服务端时间，updatedAt 同时是同步 LWW 的水位线依据；
 * - createdBy/updatedBy：创建人/修改人，取当前登录用户 ID；无认证上下文的
 *   系统写库（如注册创建用户）默认填充 {@link #SYSTEM}。
 *
 * 删除一律软删除（deleted=true），数据不物理清除。
 * 子类通过 @SuperBuilder 继承基类字段，builder 调用点签名不变。
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public abstract class BaseEntity {

    /** 系统生成的操作者标识（无认证上下文时填充） */
    public static final String SYSTEM = "SYSTEM";

    @Id
    @Column(length = 36)
    private String id;

    /** 软删除标记：删除只打标记、经同步传播，数据保留 */
    @Column(nullable = false)
    private boolean deleted;

    /** 创建时间（服务端时间，仅首次写入） */
    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** 最后修改时间（服务端时间，LWW 水位线） */
    @LastModifiedDate
    @Column(nullable = false)
    private Instant updatedAt;

    /** 创建人（用户 ID；系统生成默认 SYSTEM） */
    @CreatedBy
    @Column(nullable = false, length = 36, columnDefinition = "varchar(36) DEFAULT 'SYSTEM' NOT NULL")
    private String createdBy;

    /** 修改人（用户 ID；系统生成默认 SYSTEM） */
    @LastModifiedBy
    @Column(nullable = false, length = 36, columnDefinition = "varchar(36) DEFAULT 'SYSTEM' NOT NULL")
    private String updatedBy;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
        // 审计监听器先于本回调执行，以下仅在兜底场景生效
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
        if (createdBy == null) {
            createdBy = SYSTEM;
        }
        if (updatedBy == null) {
            updatedBy = SYSTEM;
        }
    }

    @PreUpdate
    void preUpdate() {
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }
}
