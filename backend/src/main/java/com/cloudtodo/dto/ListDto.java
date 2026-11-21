package com.cloudtodo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** 任务清单 DTO */
public record ListDto(String id, String name, Instant createdAt, Instant updatedAt, boolean deleted,
                      String folderId, String color, String icon) {

    /** 新建/更新请求（folderId/color/icon 为空表示不设置/清除） */
    public record ListRequest(
            /** 清单名称 */
            @NotBlank(message = "清单名称不能为空") @Size(max = 128, message = "清单名称最长 128 字符") String name,
            /** 所属分组 id，null 表示未分组 */
            String folderId,
            /** 清单主题色（十六进制，如 #2564cf） */
            String color,
            /** 清单 Emoji 图标 */
            String icon
    ) {
    }
}
