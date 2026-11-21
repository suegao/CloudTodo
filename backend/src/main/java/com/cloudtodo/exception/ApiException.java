package com.cloudtodo.exception;

import org.springframework.http.HttpStatus;

/** 业务异常基类，携带 HTTP 状态与消息 */
public class ApiException extends RuntimeException {

    /** 该异常对应的 HTTP 状态码，由全局异常处理器转为响应状态 */
    private final HttpStatus status;

    /** 按指定状态构造业务异常，message 为返回给客户端的错误描述 */
    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    /** 获取异常对应的 HTTP 状态码 */
    public HttpStatus getStatus() {
        return status;
    }

    /** 快捷工厂：资源不存在（HTTP 404） */
    public static ApiException notFound(String message) {
        return new NotFoundException(message);
    }

    /** 快捷工厂：资源冲突（HTTP 409，如邮箱已注册） */
    public static ApiException conflict(String message) {
        return new ConflictException(message);
    }

    /** 快捷工厂：参数不合法（HTTP 400） */
    public static ApiException badRequest(String message) {
        return new BadRequestException(message);
    }
}
