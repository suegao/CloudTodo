package com.cloudtodo.exception;

import com.cloudtodo.dto.ApiError;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.Instant;

/**
 * 全局异常处理：统一返回 JSON 错误体。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 业务异常：按异常携带的状态码返回 */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApi(ApiException e, WebRequest request) {
        return build(e.getStatus().value(), e.getStatus().getReasonPhrase(), e.getCode(), e.getMessage(), request);
    }

    /** 参数校验失败（@Valid 注解）：汇总所有字段错误信息返回 400 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException e, WebRequest request) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b)
                .orElse("参数校验失败");
        return build(400, "Bad Request", msg, request);
    }

    /** 请求体 JSON 无法解析（格式错误/类型不匹配）返回 400 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleNotReadable(HttpMessageNotReadableException e, WebRequest request) {
        return build(400, "Bad Request", "请求体无法解析: " + e.getMostSpecificCause().getMessage(), request);
    }

    /** 上传文件超过大小限制返回 413 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleMaxUpload(MaxUploadSizeExceededException e, WebRequest request) {
        return build(413, "Payload Too Large", "文件超过大小限制(200MB)", request);
    }

    /** 非法参数（多为解析类工具抛出）返回 400 */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException e, WebRequest request) {
        return build(400, "Bad Request", e.getMessage(), request);
    }

    /** Spring Security 权限不足返回 403 */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleDenied(AccessDeniedException e, WebRequest request) {
        return build(403, "Forbidden", "无权限访问", request);
    }

    /** 兜底：未预期异常记 error 日志并返回 500，避免堆栈泄露给客户端 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleOther(Exception e, WebRequest request) {
        log.error("未处理异常: ", e);
        return build(500, "Internal Server Error", "服务器内部错误: " + e.getMessage(), request);
    }

    /** 统一构造错误响应体（path 去掉描述前缀只留请求路径） */
    private ResponseEntity<ApiError> build(int status, String error, String message, WebRequest request) {
        return build(status, error, null, message, request);
    }

    private ResponseEntity<ApiError> build(int status, String error, String code, String message, WebRequest request) {
        String path = request.getDescription(false).replace("uri=", "");
        return ResponseEntity.status(status)
                .body(new ApiError(Instant.now(), status, error, code, message, path));
    }
}
