package com.cloudtodo.exception;

import org.springframework.http.HttpStatus;

/** 业务异常基类，携带 HTTP 状态、可选业务错误码与消息 */
public class ApiException extends RuntimeException {

    /** 该异常对应的 HTTP 状态码，由全局异常处理器转为响应状态 */
    private final HttpStatus status;
    /** 可选的机器可读业务错误码（如 PRO_REQUIRED / STORAGE_QUOTA_EXCEEDED） */
    private final String code;

    /** 按指定状态构造业务异常，message 为返回给客户端的错误描述 */
    public ApiException(HttpStatus status, String message) {
        this(status, null, message);
    }

    /** 按指定状态与业务错误码构造业务异常 */
    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    /** 获取异常对应的 HTTP 状态码 */
    public HttpStatus getStatus() {
        return status;
    }

    /** 获取可选业务错误码 */
    public String getCode() {
        return code;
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

    /** 快捷工厂：无权限/权益不足（HTTP 403） */
    public static ApiException forbidden(String code, String message) {
        return new ApiException(HttpStatus.FORBIDDEN, code, message);
    }
}
