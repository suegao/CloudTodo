package com.cloudtodo.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Swagger / OpenAPI 在线接口文档配置。
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI cloudTodoOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("CloudTodo 后端接口")
                        .version("1.0.0")
                        .description("""
                                CloudTodo REST API。除注册、登录外，所有业务接口均需在 Authorize 中填写登录 JWT。

                                - 客户端生成 UUID 主键，离线创建后按 id upsert。
                                - PUT 为全量覆盖语义；任务 tagIds 传 null 不修改，传空数组清空。
                                - 删除采用软删除；任务彻底清除仅追加 purged 标记。
                                - 同步以服务端 serverTime 为水位线，禁止使用客户端时间。
                                - REST 列表不分页；附件上传字段名为 file。
                                - API Key 仅限 MCP，不能访问本文档中的 REST 接口。
                                """)
                        .contact(new Contact().name("CloudTodo")))
                .servers(List.of(
                        new Server().url("/").description("当前服务地址"),
                        new Server().url("http://localhost:12313").description("本地默认地址")))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("通过 /api/auth/register 或 /api/auth/login 获取 JWT"))
                        .addSecuritySchemes("apiKey", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-Api-Key")
                                .description("仅限 MCP 端点；完整 key 仅在创建时返回一次")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
