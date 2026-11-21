package com.cloudtodo.dto;

import java.time.Instant;

/** 统一错误响应体 */
public record ApiError(Instant timestamp, int status, String error, String message, String path) {

    /* 字段说明：timestamp=错误发生时间；status=HTTP 状态码；error=状态短语（如 Not Found）；
       message=人类可读的错误描述；path=请求路径 */
}
