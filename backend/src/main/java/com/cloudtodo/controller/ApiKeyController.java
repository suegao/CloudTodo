package com.cloudtodo.controller;

import com.cloudtodo.dto.ApiKeyCreatedDto;
import com.cloudtodo.dto.ApiKeyDto;
import com.cloudtodo.dto.CreateKeyRequest;
import com.cloudtodo.service.ApiKeyService;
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
@RestController
@RequestMapping("/api/keys")
@RequiredArgsConstructor
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    @PostMapping
    public ResponseEntity<ApiKeyCreatedDto> create(@Valid @RequestBody CreateKeyRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(apiKeyService.create(req.name()));
    }

    @GetMapping
    public List<ApiKeyDto> list() {
        return apiKeyService.list();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> revoke(@PathVariable String id) {
        apiKeyService.revoke(id);
        return ResponseEntity.noContent().build();
    }
}
