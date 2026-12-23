package com.cloudtodo.commercial.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 兑换码核销请求 */
public record RedeemRequest(
        @NotBlank(message = "兑换码不能为空")
        @Size(max = 64, message = "兑换码长度不正确")
        String code
) {
}
