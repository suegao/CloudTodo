package com.cloudtodo.exception;

import org.springframework.http.HttpStatus;

/** 资源冲突异常（如邮箱已注册），对应 HTTP 409 */
public class ConflictException extends ApiException {
    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
