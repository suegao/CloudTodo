package com.cloudtodo.controller;

import com.cloudtodo.storage.StorageService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 系统信息：当前生效的存储模式等（供客户端展示与验收）。
 */
@Tag(name = "系统信息")
@RestController
@RequestMapping("/api/system")
@RequiredArgsConstructor
public class SystemController {

    private final StorageService storageService;

    /** 查询当前生效的存储模式（LOCAL / MINIO） */
    @GetMapping("/storage-info")
    public Map<String, Object> storageInfo() {
        return Map.of(
                "storageType", storageService.getType().name(),
                "local", storageService.getType() == com.cloudtodo.storage.StorageType.LOCAL,
                "minio", storageService.getType() == com.cloudtodo.storage.StorageType.MINIO);
    }
}
