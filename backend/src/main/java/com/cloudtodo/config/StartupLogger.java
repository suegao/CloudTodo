package com.cloudtodo.config;

import com.cloudtodo.storage.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 启动信息输出：附件存储模式、访问入口等（替代原 Web 页面存储徽标）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StartupLogger {

    private final StorageService storageService;
    private final Environment environment;

    /** 应用就绪后输出访问入口与运行环境信息横幅 */
    @EventListener(ApplicationReadyEvent.class)
    public void logStartupInfo() {
        String port = environment.getProperty("server.port", "8080");
        log.info("==================================================");
        log.info("CloudTodo 启动完成");
        log.info("附件存储模式: {}", storageService.describe());
        log.info("Web 端入口: http://localhost:{}", port);
        log.info("H2 控制台: http://localhost:{}/h2-console", port);
        log.info("存储模式查询: GET /api/system/storage-info");
        log.info("MCP 端点: http://localhost:{}/mcp (Streamable HTTP, Bearer JWT 鉴权)", port);
        log.info("==================================================");
    }
}
