package com.cloudtodo.service;

import com.cloudtodo.config.JwtService;
import com.cloudtodo.dto.AuthResponse;
import com.cloudtodo.dto.LoginRequest;
import com.cloudtodo.dto.RegisterRequest;
import com.cloudtodo.dto.UserDto;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.ConflictException;
import com.cloudtodo.exception.UnauthorizedException;
import com.cloudtodo.repository.UserRepository;
import com.cloudtodo.util.CurrentUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 账号服务：注册 / 登录 / 当前用户。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CurrentUserService currentUserService;

    /** 注册：邮箱查重后创建账号（密码存 BCrypt 哈希，明文不落日志） */
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        log.info("用户注册 email={} displayName={}", email, req.displayName());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("该邮箱已被注册");
        }
        User user = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(req.password()))
                .displayName(req.displayName().trim())
                .build();
        user = userRepository.save(user);
        log.info("用户注册完成 userId={} email={}", user.getId(), email);
        return buildAuthResponse(user);
    }

    /** 登录：邮箱 + BCrypt 密码校验；凭据错误统一报「邮箱或密码错误」避免账号枚举 */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        String email = req.email().trim().toLowerCase();
        log.info("用户登录 email={}", email);
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("邮箱或密码错误"));
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("邮箱或密码错误");
        }
        log.info("用户登录成功 userId={} email={}", user.getId(), email);
        return buildAuthResponse(user);
    }

    /** 获取当前登录用户信息 */
    @Transactional(readOnly = true)
    public UserDto me() {
        User user = currentUserService.get();
        return new UserDto(user.getId(), user.getEmail(), user.getDisplayName(), user.getCreatedAt());
    }

    /** 签发 JWT 并组装登录/注册响应 */
    private AuthResponse buildAuthResponse(User user) {
        String token = jwtService.generateToken(user);
        return new AuthResponse(token, jwtService.getExpiration(token),
                new UserDto(user.getId(), user.getEmail(), user.getDisplayName(), user.getCreatedAt()));
    }
}
