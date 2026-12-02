package com.cloudtodo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** 每日习惯 DTO。 */
public record HabitDto(
        String id,
        String name,
        String icon,
        String color,
        boolean archived,
        boolean deleted,
        Instant createdAt,
        Instant updatedAt
) {

    public static String validateColor(String color) {
        if (color == null || color.isBlank()) return null;
        String value = color.trim();
        if (!value.matches("^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})$")) {
            throw new IllegalArgumentException("习惯颜色格式不正确，仅允许 #RGB 或 #RRGGBB");
        }
        return value;
    }

    /** 新建请求；id 可由客户端离线生成。 */
    public record HabitRequest(
            String id,
            @NotBlank(message = "习惯名称不能为空") @Size(max = 128, message = "习惯名称最长 128 字符") String name,
            @Size(max = 32, message = "习惯图标最长 32 字符") String icon,
            String color
    ) {
        public HabitRequest {
            name = name == null ? null : name.trim();
            color = validateColor(color);
        }
    }

    /** PUT 全量更新；archived 表示归档/恢复。 */
    public record HabitUpdateRequest(
            @NotBlank(message = "习惯名称不能为空") @Size(max = 128, message = "习惯名称最长 128 字符") String name,
            @Size(max = 32, message = "习惯图标最长 32 字符") String icon,
            String color,
            boolean archived
    ) {
        public HabitUpdateRequest {
            name = name == null ? null : name.trim();
            color = validateColor(color);
        }
    }
}
