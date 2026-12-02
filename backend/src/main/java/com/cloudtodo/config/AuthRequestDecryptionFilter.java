package com.cloudtodo.config;

import com.cloudtodo.exception.ApiException;
import com.cloudtodo.service.AuthCryptoService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 仅拦截登录/注册 POST，解密后重建请求体；解密错误统一 400，不返回密码或密钥细节。 */
@Component
@RequiredArgsConstructor
public class AuthRequestDecryptionFilter extends OncePerRequestFilter {
    private final AuthCryptoProperties properties;
    private final AuthCryptoService cryptoService;
    private final ObjectMapper objectMapper;
    private final Map<String, Instant> replayCache = new ConcurrentHashMap<>();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !properties.isEnabled() || !"POST".equalsIgnoreCase(request.getMethod())
                || !("/api/auth/login".equals(path) || "/api/auth/register".equals(path));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        try {
            String body = new String(request.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            Map<?, ?> envelope;
            try {
                envelope = objectMapper.readValue(body, Map.class);
            } catch (Exception e) {
                throw badRequest();
            }
            if (envelope == null || envelope.containsKey("email") || envelope.containsKey("password")) {
                throw badRequest();
            }
            String requestId = String.valueOf(envelope.get("requestId"));
            if (requestId.isBlank() || "null".equals(requestId)) throw badRequest();
            String plain = cryptoService.decrypt(body, String.valueOf(envelope.get("keyId")), path);
            long now = System.currentTimeMillis();
            replayCache.entrySet().removeIf(e -> e.getValue().toEpochMilli()
                    + properties.getReplayTtlSeconds() * 1000 <= now);
            if (replayCache.putIfAbsent(requestId, Instant.now()) != null) throw badRequest();
            chain.doFilter(new CachedBodyRequest(request, plain), response);
        } catch (ApiException e) {
            writeError(response);
        } catch (Exception e) {
            writeError(response);
        }
    }

    private void writeError(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.BAD_REQUEST.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), Map.of("status", 400, "error", "Bad Request",
                "message", "认证请求无效", "timestamp", Instant.now().toString()));
    }

    private ApiException badRequest() {
        return new ApiException(HttpStatus.BAD_REQUEST, "认证请求无效") { };
    }

    /** 只暴露已解密 UTF-8 JSON 的字节流，避免重复读取原始信封。 */
    private static final class CachedBodyRequest extends HttpServletRequestWrapper {
        private final String body;
        private CachedBodyRequest(HttpServletRequest request, String body) { super(request); this.body = body; }
        @Override public String getContentType() { return MediaType.APPLICATION_JSON_VALUE; }
        @Override public int getContentLength() { return body.getBytes(StandardCharsets.UTF_8).length; }
        @Override public long getContentLengthLong() { return getContentLength(); }
        @Override public ServletInputStream getInputStream() {
            ByteArrayInputStream input = new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));
            return new ServletInputStream() {
                @Override public int read() { return input.read(); }
                @Override public boolean isFinished() { return input.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener listener) { }
            };
        }
        @Override public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
