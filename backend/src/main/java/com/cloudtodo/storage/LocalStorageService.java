package com.cloudtodo.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * 本地磁盘存储实现。文件按 storage.local.root-path 配置的根目录存放，
 * key 形如 "2026/11/<uuid>.png"（由服务层生成）。
 */
@Slf4j
public class LocalStorageService implements StorageService {

    /** 存储根目录（绝对路径，启动时自动创建） */
    private final Path root;

    /** 初始化并确保根目录存在 */
    public LocalStorageService(StorageProperties properties) {
        this.root = Paths.get(properties.getLocal().getRootPath()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("无法创建本地存储目录: " + root, e);
        }
    }

    @Override
    public StorageType getType() {
        return StorageType.LOCAL;
    }

    @Override
    public void put(String key, InputStream data, long size, String contentType) throws IOException {
        Path target = resolve(key);
        Files.createDirectories(target.getParent());
        Files.copy(data, target, StandardCopyOption.REPLACE_EXISTING);
    }

    @Override
    public InputStream get(String key) throws IOException {
        Path target = resolve(key);
        if (!Files.exists(target)) {
            throw new IOException("文件不存在: " + key);
        }
        return Files.newInputStream(target);
    }

    @Override
    public void delete(String key) throws IOException {
        Path target = resolve(key);
        Files.deleteIfExists(target);
    }

    @Override
    public boolean exists(String key) throws IOException {
        return Files.exists(resolve(key));
    }

    @Override
    public String createDownloadUrl(String key, String contentType, String downloadName) {
        // 本地存储不生成外链，控制器走流式下载
        return null;
    }

    @Override
    public String describe() {
        return "本地磁盘（root=" + root + "）";
    }

    /** 解析并校验 key，防止路径穿越 */
    private Path resolve(String key) {
        if (!StringUtils.hasText(key) || key.contains("..")) {
            throw new SecurityException("非法存储键: " + key);
        }
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root)) {
            throw new SecurityException("非法存储键(越界): " + key);
        }
        return target;
    }
}
