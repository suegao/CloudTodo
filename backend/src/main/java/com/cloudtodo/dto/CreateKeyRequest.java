package com.cloudtodo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 创建 API Key 请求 */
public record CreateKeyRequest(
        /** Key 用途名称（如 Claude Code），便于在列表中辨认 */
        @NotBlank(message = "名称不能为空")
        @Size(max = 128, message = "名称最长 128 字符")
        String name) {
}
