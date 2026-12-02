package com.cloudtodo.controller;

import com.cloudtodo.dto.ApiKeyCreatedDto;
import com.cloudtodo.dto.ApiKeyDto;
import com.cloudtodo.dto.CreateKeyRequest;
import com.cloudtodo.service.ApiKeyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * API Key 管理：仅登录用户可管理自己的 Key，数据按用户隔离。
 * Key 仅供 MCP 端点认证使用，见 docs/MCP.md。
 */
@Tag(name = "API Key 管理")
@RestController
@RequestMapping("/api/keys")
@RequiredArgsConstructor
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    /** 创建 API Key（明文仅本次返回，每用户上限 10 个） */
    @Operation(summary = "创建 API Key", description = "明文仅本次返回，每个用户最多创建 10 个 Key。")
    @PostMapping
    public ResponseEntity<ApiKeyCreatedDto> create(@Valid @RequestBody CreateKeyRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(apiKeyService.create(req.name()));
    }

    /** 当前用户的 Key 列表（仅展示前缀） */
    @Operation(summary = "查询 API Key 列表", description = "返回当前用户的 API Key，仅展示密钥前缀。")
    @GetMapping
    public List<ApiKeyDto> list() {
        return apiKeyService.list();
    }

    /** 吊销 Key（软删除，立即失效） */
    @Operation(summary = "吊销 API Key", description = "软删除指定 Key，吊销后立即失效。")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> revoke(@PathVariable String id) {
        apiKeyService.revoke(id);
        return ResponseEntity.noContent().build();
    }
}
