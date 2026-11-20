package com.cloudtodo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * MCP 专用 API Key。明文仅在创建时返回一次，库里只存 SHA-256 哈希
 * （高熵随机串无需慢哈希，且认证需按哈希索引查询）。
 * 不参与同步协议，吊销即物理删除，无需软删除标记。
 */
@Entity
@Table(name = "api_keys", indexes = {
        @Index(columnList = "key_hash", unique = true),
        @Index(columnList = "user_id")
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class ApiKey {

    @Id
    @Column(length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 名称（如 Claude Code），便于辨认用途 */
    @Column(nullable = false, length = 128)
    private String name;

    /** SHA-256 哈希（hex），认证按此索引查询 */
    @Column(nullable = false, length = 64)
    private String keyHash;

    /** 明文前缀，仅用于界面展示辨认 */
    @Column(nullable = false, length = 16)
    private String keyPrefix;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** 最近一次成功认证时间（节流更新，避免每请求写库） */
    private Instant lastUsedAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
