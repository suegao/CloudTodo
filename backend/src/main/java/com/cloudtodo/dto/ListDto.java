package com.cloudtodo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** 任务清单 DTO */
public record ListDto(String id, String name, Instant createdAt, Instant updatedAt, boolean deleted,
                      String folderId, String color, String icon) {

    /** 校验并规范化清单颜色，防止非法值进入 style 属性。 */
    public static String validateColor(String color) {
        if (color == null || color.isBlank()) {
            return null;
        }
        String value = color.trim();
        if (!value.matches("^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})$")) {
            throw new IllegalArgumentException("清单颜色格式不正确，仅允许 #RGB 或 #RRGGBB");
        }
        return value;
    }

    /** 新建/更新请求（folderId/color/icon 为空表示不设置/清除） */
    public record ListRequest(
            /** 清单名称 */
            @NotBlank(message = "清单名称不能为空") @Size(max = 128, message = "清单名称最长 128 字符") String name,
            /** 所属分组 id，null 表示未分组 */
            String folderId,
            /** 清单主题色，仅允许 null/空/#RGB/#RRGGBB */
            String color,
            /** 清单 Emoji 图标 */
            String icon
    ) {
        public ListRequest {
            color = validateColor(color);
        }
    }
}
