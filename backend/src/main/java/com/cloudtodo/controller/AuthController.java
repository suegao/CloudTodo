package com.cloudtodo.controller;

import com.cloudtodo.dto.AuthResponse;
import com.cloudtodo.dto.LoginRequest;
import com.cloudtodo.dto.RegisterRequest;
import com.cloudtodo.dto.UserDto;
import com.cloudtodo.service.AuthService;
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
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /** 注册新账号（邮箱重复返回 409；成功直接返回登录态） */
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest req) {
        return ResponseEntity.ok(authService.register(req));
    }

    /** 登录（凭据错误统一返回 401「邮箱或密码错误」） */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest req) {
        return ResponseEntity.ok(authService.login(req));
    }

    /** 获取当前登录用户信息 */
    @GetMapping("/me")
    public UserDto me() {
        return authService.me();
    }
}
