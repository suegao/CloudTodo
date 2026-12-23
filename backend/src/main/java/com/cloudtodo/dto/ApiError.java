package com.cloudtodo.dto;

import java.time.Instant;

/** 统一错误响应体（code 可选，非空时输出机器可读错误码，兼容既有响应） */
public record ApiError(Instant timestamp, int status, String error, String code, String message, String path) {

    public ApiError(Instant timestamp, int status, String error, String message, String path) {
        this(timestamp, status, error, null, message, path);
    }

    /* 字段说明：timestamp=错误发生时间；status=HTTP 状态码；error=状态短语（如 Not Found）；
       code=可选业务错误码（如 PRO_REQUIRED / STORAGE_QUOTA_EXCEEDED）；message=人类可读的错误描述；path=请求路径 */
}
