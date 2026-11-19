package com.cloudtodo.storage;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * MinIO 对象存储实现单元测试（Mock MinioClient，无需真实服务端）。
 */
class MinioStorageServiceTest {

    private MinioClient client;
    private MinioStorageService service;

    @BeforeEach
    void setUp() throws Exception {
        client = mock(MinioClient.class);
        StorageProperties props = new StorageProperties();
        props.getMinio().setBucket("test-bucket");
        when(client.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);
        service = new MinioStorageService(client, props);
    }

    @Test
    void putSendsToBucket() throws Exception {
        byte[] data = "hello".getBytes(StandardCharsets.UTF_8);
        service.put("2026/11/x.bin", new ByteArrayInputStream(data), data.length, "text/plain");

        ArgumentCaptor<PutObjectArgs> captor = ArgumentCaptor.forClass(PutObjectArgs.class);
        verify(client).putObject(captor.capture());
        assertEquals("test-bucket", captor.getValue().bucket());
        assertEquals("2026/11/x.bin", captor.getValue().object());
    }

    @Test
    void getReturnsStream() throws Exception {
        byte[] data = "content".getBytes(StandardCharsets.UTF_8);
        GetObjectResponse response = mock(GetObjectResponse.class);
        when(response.readAllBytes()).thenReturn(data);
        when(client.getObject(any(GetObjectArgs.class))).thenReturn(response);

        try (InputStream in = service.get("k")) {
            assertArrayEquals(data, in.readAllBytes());
        }
    }

    @Test
    void deleteRemovesObject() throws Exception {
        service.delete("k");
        ArgumentCaptor<RemoveObjectArgs> captor = ArgumentCaptor.forClass(RemoveObjectArgs.class);
        verify(client).removeObject(captor.capture());
        assertEquals("k", captor.getValue().object());
    }

    @Test
    void existsTrueWhenStatSucceeds() throws Exception {
        when(client.statObject(any(StatObjectArgs.class))).thenReturn(mock(StatObjectResponse.class));
        assertTrue(service.exists("k"));
    }

    @Test
    void createDownloadUrlReturnsPresigned() throws Exception {
        when(client.getPresignedObjectUrl(any())).thenReturn("http://minio/presigned?sig=1");
        String url = service.createDownloadUrl("k", "text/plain", "f.txt");
        assertEquals("http://minio/presigned?sig=1", url);
    }

    @Test
    void typeIsMinio() {
        assertEquals(StorageType.MINIO, service.getType());
    }
}
