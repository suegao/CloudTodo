package com.cloudtodo.exception;

import org.springframework.http.HttpStatus;

/** 业务异常基类，携带 HTTP 状态与消息 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public static ApiException notFound(String message) {
        return new NotFoundException(message);
    }

    public static ApiException conflict(String message) {
        return new ConflictException(message);
    }

    public static ApiException badRequest(String message) {
        return new BadRequestException(message);
    }
}
