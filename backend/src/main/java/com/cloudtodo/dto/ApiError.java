package com.cloudtodo.dto;

import java.time.Instant;

/** 统一错误响应体 */
public record ApiError(Instant timestamp, int status, String error, String message, String path) {
}
