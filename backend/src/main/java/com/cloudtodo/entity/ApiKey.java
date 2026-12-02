package com.cloudtodo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;


/**
 * MCP 专用 API Key。明文仅在创建时返回一次，库里只存 SHA-256 哈希
 * （高熵随机串无需慢哈希，且认证需按哈希索引查询）。
 * 不参与同步协议；吊销为软删除（deleted=true），Key 立即失效但记录保留。
 */
@Entity
@Table(name = "api_keys", indexes = {
        @Index(name = "ux_idx_ApiKey_idx01", columnList = "key_hash", unique = true),
        @Index(name = "idx_ApiKey_idx02", columnList = "user_id")
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class ApiKey extends BaseEntity {

    /** 所属用户（数据按用户隔离的归属方） */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 名称（如 Claude Code），便于辨认用途 */
    @Column(nullable = false, length = 128, name = "name")
    private String name;

    /** SHA-256 哈希（hex），认证按此索引查询 */
    @Column(nullable = false, length = 64, name = "key_hash")
    private String keyHash;

    /** 明文前缀，仅用于界面展示辨认 */
    @Column(nullable = false, length = 16, name = "key_prefix")
    private String keyPrefix;

    /** 最近一次成功认证时间（节流更新，避免每请求写库） */
    @Column(name = "last_used_at")
    private LocalDateTime lastUsedAt;
}
