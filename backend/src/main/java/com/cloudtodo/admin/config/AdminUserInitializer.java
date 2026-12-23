package com.cloudtodo.admin.config;

import com.cloudtodo.admin.entity.AdminRole;
import com.cloudtodo.admin.entity.AdminUser;
import com.cloudtodo.admin.repository.AdminUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.security.SecureRandom;
import java.util.Set;

/**
 * 启动时初始化首个超级管理员：仅当 admin_users 表为空时执行。
 * 随机生成的初始密码不再写入应用日志（避免日志采集泄露后台全权限凭据）：
 * dev profile 直接打印便于本地开发，其他环境写入 password-file（首次登录后请删除该文件）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminUserInitializer implements ApplicationRunner {

    private static final String DEFAULT_USERNAME = "admin";
    private static final String PASSWORD_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789!@#$%^&*";
    private static final int GENERATED_LENGTH = 16;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AdminUserRepository adminUserRepository;
    private final AdminProperties adminProperties;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (adminUserRepository.countByDeletedFalse() > 0) {
            return;
        }
        String username = StringUtils.hasText(adminProperties.getInit().getUsername())
                ? adminProperties.getInit().getUsername().trim()
                : DEFAULT_USERNAME;
        String configuredPwd = adminProperties.getInit().getPassword();
        boolean generated = !StringUtils.hasText(configuredPwd);
        String password = generated ? generatePassword() : configuredPwd;

        adminUserRepository.save(AdminUser.builder()
                .username(username)
                .passwordHash(passwordEncoder.encode(password))
                .displayName("超级管理员")
                .role(AdminRole.SUPER_ADMIN)
                .build());

        if (!generated) {
            log.info("已根据 ADMIN_INIT_USERNAME/PASSWORD 初始化首个超级管理员: {}", username);
            return;
        }
        if (isDevProfile()) {
            log.warn("==================================================");
            log.warn("检测到 admin_users 为空且未配置 ADMIN_INIT_PASSWORD，已自动创建初始超管：");
            log.warn("管理员用户名: {}", username);
            log.warn("初始随机密码: {} (dev profile 打印，请立即登录并修改)", password);
            log.warn("==================================================");
            return;
        }
        Path target = writePasswordFile(username, password);
        log.warn("检测到 admin_users 为空，已自动创建初始超管 username={}；明文密码未写入日志，请从 {} 读取后立即修改并删除该文件",
                username, target.toAbsolutePath());
    }

    /** 非 dev 环境：把一次性初始密码落到受限权限文件，避免明文进日志 */
    private Path writePasswordFile(String username, String password) {
        Path target = Paths.get(adminProperties.getInit().getPasswordFile()).toAbsolutePath();
        try {
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            String content = "username=" + username + "\npassword=" + password + "\n";
            Files.writeString(target, content, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
            restrictPermissions(target);
            return target;
        } catch (IOException e) {
            // 写盘失败也不能退回打印明文：直接启动失败并给出可操作指引
            throw new IllegalStateException("初始管理员随机密码写盘失败，请检查 " + target
                    + " 的目录权限，或改用 ADMIN_INIT_PASSWORD 显式指定密码", e);
        }
    }

    private static void restrictPermissions(Path target) {
        try {
            Files.setPosixFilePermissions(target, Set.of(
                    PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException | IOException e) {
            // Windows 等非 POSIX 文件系统：忽略权限设置（已在日志中提示及时删除）
            log.debug("跳过初始密码文件权限收紧（当前文件系统不支持 POSIX 权限）: {}", e.getMessage());
        }
    }

    private boolean isDevProfile() {
        for (String profile : environment.getActiveProfiles()) {
            if ("dev".equalsIgnoreCase(profile) || "local".equalsIgnoreCase(profile)) {
                return true;
            }
        }
        return false;
    }

    private static String generatePassword() {
        StringBuilder sb = new StringBuilder(GENERATED_LENGTH);
        for (int i = 0; i < GENERATED_LENGTH; i++) {
            sb.append(PASSWORD_CHARS.charAt(SECURE_RANDOM.nextInt(PASSWORD_CHARS.length())));
        }
        return sb.toString();
    }
}
