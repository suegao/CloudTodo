package com.cloudtodo.config;

import com.cloudtodo.storage.LocalStorageService;
import com.cloudtodo.storage.MinioStorageService;
import com.cloudtodo.storage.StorageConfig;
import com.cloudtodo.storage.StorageProperties;
import com.cloudtodo.storage.StorageService;
import io.minio.BucketExistsArgs;
import io.minio.MinioClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 存储装配测试：默认本地存储；配置 minio 时切换对象存储。
 */
class StorageConfigTest {

    @TempDir
    Path tempDir;

    private final StorageConfig config = new StorageConfig();

    @Test
    void defaultBeanIsLocal() {
        new ApplicationContextRunner()
                .withUserConfiguration(StorageConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(StorageService.class);
                    assertThat(context.getBean(StorageService.class)).isInstanceOf(LocalStorageService.class);
                });
    }

    @Test
    void directBeanCreation() {
        StorageProperties props = new StorageProperties();
        props.getLocal().setRootPath(tempDir.toString());
        assertThat(config.localStorageService(props)).isInstanceOf(LocalStorageService.class);
        assertThat(config.minioClient(props)).isNotNull();
        assertThat(config.minioStorageService(mockClient(), props)).isInstanceOf(MinioStorageService.class);
    }

    private MinioClient mockClient() {
        MinioClient client = mock(MinioClient.class);
        try {
            when(client.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return client;
    }
}
