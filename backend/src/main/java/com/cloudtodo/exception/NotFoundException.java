package com.cloudtodo.exception;

import org.springframework.http.HttpStatus;

/** 资源不存在异常（含不属于当前用户被隐藏的情况），对应 HTTP 404 */
public class NotFoundException extends ApiException {
    public NotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, message);
    }
}
