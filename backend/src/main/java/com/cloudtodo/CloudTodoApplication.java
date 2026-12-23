package com.cloudtodo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * CloudTodo 后端服务入口。
 * 默认 H2 文件库 + 本地存储，零外部依赖启动：
 *   mvn spring-boot:run
 * 页面: http://localhost:8080
 */
@SpringBootApplication
@EnableScheduling
public class CloudTodoApplication {

    /** Spring Boot 启动入口 */
    public static void main(String[] args) {
        SpringApplication.run(CloudTodoApplication.class, args);
    }
}
