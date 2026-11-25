package com.cloudtodo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * 任务标签 DTO。
 */
public record TagDto(
        /** 标签 id（客户端可生成的 UUID） */
        String id,
        /** 标签名称 */
        String name,
        /** 软删除标记 */
        boolean deleted,
        /** 创建时间 */
        Instant createdAt,
        /** 最后更新时间（同步水位线） */
        Instant updatedAt
) {

    /** 新建/更新请求（PUT 全量覆盖语义） */
    public record TagRequest(
            /** 标签名称（同一用户下唯一） */
            @NotBlank(message = "标签名称不能为空") @Size(max = 64, message = "标签名称最长 64 字符") String name
    ) {
    }
}
