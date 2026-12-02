package com.cloudtodo.service;

import com.cloudtodo.config.AuthCryptoProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 单机 IP+邮箱窗口限流与失败递增延迟；仅登录使用，注册不受影响。 */
@Service
@RequiredArgsConstructor
public class AuthRateLimiter {
    private final AuthCryptoProperties properties;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public void check(String ip, String email) {
        if (!properties.isRateLimitEnabled()) return;
        long now = System.currentTimeMillis();
        windows.entrySet().removeIf(e -> e.getValue().start + properties.getRateLimitWindowSeconds() * 1000L <= now);
        Window window = windows.computeIfAbsent(ip + "|" + email, k -> new Window(now));
        synchronized (window) {
            if (window.start + properties.getRateLimitWindowSeconds() * 1000L <= now) {
                window.start = now; window.count = 0; window.failures = 0;
            }
            if (++window.count > properties.getRateLimitMaxAttempts()) {
                throw new com.cloudtodo.exception.ApiException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,
                        "登录尝试过于频繁，请稍后重试");
            }
        }
    }

    public void failure(String ip, String email) {
        if (!properties.isRateLimitEnabled()) return;
        Window window = windows.get(ip + "|" + email);
        int delay = 0;
        if (window != null) {
            synchronized (window) {
                window.failures++;
                delay = (int) Math.min(5000L, properties.getFailureDelayMillis() * window.failures);
            }
        }
        if (delay > 0) {
            try { Thread.sleep(delay); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
    }

    public void success(String ip, String email) {
        windows.remove(ip + "|" + email);
    }

    private static final class Window {
        private long start; private int count; private int failures;
        private Window(long start) { this.start = start; }
    }
}
