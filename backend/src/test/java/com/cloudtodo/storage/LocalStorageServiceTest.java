package com.cloudtodo.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 本地存储实现单元测试。
 */
class LocalStorageServiceTest {

    @TempDir
    Path tempDir;

    private LocalStorageService service() {
        StorageProperties props = new StorageProperties();
        props.getLocal().setRootPath(tempDir.toString());
        return new LocalStorageService(props);
    }

    @Test
    void putGetDeleteRoundtrip() throws IOException {
        LocalStorageService svc = service();
        byte[] data = "你好 CloudTodo".getBytes(StandardCharsets.UTF_8);
        svc.put("2026/11/a.txt", new ByteArrayInputStream(data), data.length, "text/plain");

        assertTrue(svc.exists("2026/11/a.txt"));
        try (InputStream in = svc.get("2026/11/a.txt")) {
            assertArrayEquals(data, in.readAllBytes());
        }
        // 文件确实落在配置的根目录下
        assertTrue(Files.exists(tempDir.resolve("2026/11/a.txt")));

        svc.delete("2026/11/a.txt");
        assertFalse(svc.exists("2026/11/a.txt"));
    }

    @Test
    void getMissingFileThrows() {
        LocalStorageService svc = service();
        assertThrows(IOException.class, () -> svc.get("2026/11/missing.txt"));
    }

    @Test
    void deleteMissingFileIsNoop() throws IOException {
        LocalStorageService svc = service();
        assertDoesNotThrow(() -> svc.delete("2026/11/missing.txt"));
    }

    @Test
    void pathTraversalRejected() {
        LocalStorageService svc = service();
        assertThrows(SecurityException.class, () ->
                svc.put("../evil.txt", new ByteArrayInputStream(new byte[0]), 0, "text/plain"));
        assertThrows(SecurityException.class, () ->
                svc.put("a/../../evil.txt", new ByteArrayInputStream(new byte[0]), 0, "text/plain"));
        assertThrows(SecurityException.class, () -> svc.get(".."));
    }

    @Test
    void overwriteExistingKey() throws IOException {
        LocalStorageService svc = service();
        byte[] v1 = "v1".getBytes(StandardCharsets.UTF_8);
        byte[] v2 = "v2".getBytes(StandardCharsets.UTF_8);
        svc.put("k.bin", new ByteArrayInputStream(v1), v1.length, null);
        svc.put("k.bin", new ByteArrayInputStream(v2), v2.length, null);
        try (InputStream in = svc.get("k.bin")) {
            assertArrayEquals(v2, in.readAllBytes());
        }
    }
}
