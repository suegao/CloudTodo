package com.cloudtodo.exception;

import org.springframework.http.HttpStatus;

/** 参数不合法异常，对应 HTTP 400 */
public class BadRequestException extends ApiException {
    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
