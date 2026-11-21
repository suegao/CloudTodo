package com.cloudtodo.storage;

import io.minio.MinioClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 存储 Bean 装配：
 * storage.type=minio  -> MinioStorageService（对象存储）
 * storage.type=local   -> LocalStorageService（本地磁盘，默认）
 */
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class StorageConfig {

    /** MinIO 客户端（仅 storage.type=minio 时装配） */
    @Bean
    @ConditionalOnProperty(name = "storage.type", havingValue = "minio")
    public MinioClient minioClient(StorageProperties properties) {
        StorageProperties.Minio m = properties.getMinio();
        return MinioClient.builder()
                .endpoint(m.getEndpoint())
                .credentials(m.getAccessKey(), m.getSecretKey())
                .build();
    }

    /** MinIO 存储实现（仅 storage.type=minio 时装配） */
    @Bean
    @ConditionalOnProperty(name = "storage.type", havingValue = "minio")
    public StorageService minioStorageService(MinioClient minioClient, StorageProperties properties) {
        return new MinioStorageService(minioClient, properties);
    }

    /** 本地磁盘存储实现（默认，storage.type 未配置或为 local 时装配） */
    @Bean
    @ConditionalOnProperty(name = "storage.type", havingValue = "local", matchIfMissing = true)
    public StorageService localStorageService(StorageProperties properties) {
        return new LocalStorageService(properties);
    }
}
