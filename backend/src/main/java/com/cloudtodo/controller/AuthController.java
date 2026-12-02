package com.cloudtodo.controller;

import com.cloudtodo.dto.AuthResponse;
import com.cloudtodo.dto.LoginRequest;
import com.cloudtodo.dto.RegisterRequest;
import com.cloudtodo.dto.UserDto;
import com.cloudtodo.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 账号：注册 / 登录 / 当前用户。
 */
@Tag(name = "账号认证")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final com.cloudtodo.config.AuthCryptoProperties cryptoProperties;

    /** 获取认证公钥；首次信任由客户端缓存指纹，后续严格比对。 */
    @Operation(summary = "获取认证加密公钥", description = "启用认证加密时可用，返回公钥及 SHA-256 指纹。")
    @GetMapping("/crypto-key")
    public ResponseEntity<java.util.Map<String, Object>> cryptoKey() {
        if (!cryptoProperties.isEnabled()) {
            throw new com.cloudtodo.exception.ApiException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "认证加密未启用");
        }
        return ResponseEntity.ok(authService.cryptoKeyInfo());
    }

    /** 注册新账号（邮箱重复返回 409；成功直接返回登录态） */
    @Operation(summary = "注册新账号", description = "邮箱重复返回 409；注册成功后直接返回登录态。")
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest req) {
        return ResponseEntity.ok(authService.register(req));
    }

    /** 登录（凭据错误统一返回 401「邮箱或密码错误」） */
    @Operation(summary = "账号登录", description = "凭据错误统一返回 401「邮箱或密码错误」。")
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest req,
                                              jakarta.servlet.http.HttpServletRequest request) {
        return ResponseEntity.ok(authService.login(req, request.getRemoteAddr()));
    }

    /** 获取当前登录用户信息 */
    @Operation(summary = "获取当前用户", description = "返回当前登录用户的基本信息。")
    @GetMapping("/me")
    public UserDto me() {
        return authService.me();
    }
}
