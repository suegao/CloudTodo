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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 账号服务：注册 / 登录 / 当前用户。
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CurrentUserService currentUserService;

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("该邮箱已被注册");
        }
        User user = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(req.password()))
                .displayName(req.displayName().trim())
                .build();
        user = userRepository.save(user);
        return buildAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        User user = userRepository.findByEmail(req.email().trim().toLowerCase())
                .orElseThrow(() -> new UnauthorizedException("邮箱或密码错误"));
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("邮箱或密码错误");
        }
        return buildAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public UserDto me() {
        User user = currentUserService.get();
        return new UserDto(user.getId(), user.getEmail(), user.getDisplayName(), user.getCreatedAt());
    }

    private AuthResponse buildAuthResponse(User user) {
        String token = jwtService.generateToken(user);
        return new AuthResponse(token, jwtService.getExpiration(token),
                new UserDto(user.getId(), user.getEmail(), user.getDisplayName(), user.getCreatedAt()));
    }
}
