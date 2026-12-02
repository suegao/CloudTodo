package com.cloudtodo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.UUID;

/** 内部雪花主键与对外 UUID 分离；审计时间使用 LocalDateTime。 */
@MappedSuperclass
@EntityListeners({AuditingEntityListener.class, BaseEntityListener.class})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@SuperBuilder
public abstract class BaseEntity {
    public static final String SYSTEM = "SYSTEM";

    @Id
    @Column(name = "id")
    private Long id;

    @Column(name = "external_id", nullable = false, unique = true, length = 50)
    private String externalId;

    @Column(name = "del", nullable = false)
    @lombok.Builder.Default
    private Boolean deleted = false;

    @Column(name = "status", nullable = false)
    @lombok.Builder.Default
    private Boolean status = true;

    @CreatedDate
    @Column(name = "create_time", nullable = false, updatable = false)
    private LocalDateTime createTime;

    @LastModifiedDate
    @Column(name = "update_time", nullable = false)
    private LocalDateTime updateTime;

    @CreatedBy
    @Column(name = "create_by", nullable = false, length = 50)
    private String createdBy;

    @Column(name = "create_by_name", nullable = false, length = 128)
    private String createdByName;

    @LastModifiedBy
    @Column(name = "update_by", nullable = false, length = 50)
    private String updatedBy;

    @Column(name = "update_by_name", nullable = false, length = 128)
    private String updatedByName;

    @Column(name = "tenant_id", length = 50)
    private String tenantId;

    /** 兼容既有调用：对外业务 id 始终是 UUID。 */
    public String getId() { return externalId; }
    public void setId(String externalId) { this.externalId = externalId; }
    public Long getIdInternal() { return id; }
    public void setInternalId(Long id) { this.id = id; }

}
