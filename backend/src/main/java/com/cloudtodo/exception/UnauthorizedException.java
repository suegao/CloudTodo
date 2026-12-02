package com.cloudtodo.exception;

import org.springframework.http.HttpStatus;

/** 未认证/凭据无效异常（token 过期、API Key 无效、密码错误等），对应 HTTP 401 */
public class UnauthorizedException extends ApiException {
    public UnauthorizedException(String message) {
        super(HttpStatus.UNAUTHORIZED, message);
    }

    public UnauthorizedException(String message, HttpStatus status) {
        super(status, message);
    }
}
