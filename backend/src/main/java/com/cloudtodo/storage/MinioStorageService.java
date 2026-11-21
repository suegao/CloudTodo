package com.cloudtodo.storage;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

/**
 * MinIO（S3 兼容）对象存储实现。
 * 启用方式：storage.type=minio，并配置 endpoint/access-key/secret-key/bucket。
 */
@Slf4j
public class MinioStorageService implements StorageService {

    private final MinioClient client;
    /** 存储桶名 */
    private final String bucket;
    /** 服务地址（仅用于 describe 展示） */
    private final String endpoint;

    /** 初始化时校验连通性并确保 bucket 存在，失败即启动失败（快速暴露配置问题） */
    public MinioStorageService(MinioClient client, StorageProperties properties) {
        this.client = client;
        this.bucket = properties.getMinio().getBucket();
        this.endpoint = properties.getMinio().getEndpoint();
        try {
            ensureBucket();
        } catch (Exception e) {
            throw new IllegalStateException("无法连接 MinIO 或创建 bucket: " + bucket, e);
        }
    }

    /** 检查 bucket 是否存在，不存在则自动创建 */
    private void ensureBucket() throws Exception {
        boolean exists = client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
        if (!exists) {
            client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            log.info("MinIO bucket 已自动创建: {}", bucket);
        }
    }

    @Override
    public StorageType getType() {
        return StorageType.MINIO;
    }

    @Override
    public void put(String key, InputStream data, long size, String contentType) throws IOException {
        try {
            client.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(key)
                    .stream(data, size, -1)
                    .contentType(contentType)
                    .build());
        } catch (Exception e) {
            throw new IOException("MinIO 上传失败: " + key, e);
        }
    }

    @Override
    public InputStream get(String key) throws IOException {
        try {
            return client.getObject(GetObjectArgs.builder()
                    .bucket(bucket)
                    .object(key)
                    .build());
        } catch (Exception e) {
            throw new IOException("MinIO 下载失败: " + key, e);
        }
    }

    @Override
    public void delete(String key) throws IOException {
        try {
            client.removeObject(RemoveObjectArgs.builder()
                    .bucket(bucket)
                    .object(key)
                    .build());
        } catch (Exception e) {
            throw new IOException("MinIO 删除失败: " + key, e);
        }
    }

    @Override
    public boolean exists(String key) throws IOException {
        try {
            client.statObject(StatObjectArgs.builder()
                    .bucket(bucket)
                    .object(key)
                    .build());
            return true;
        } catch (ErrorResponseException e) {
            // NoSuchKey = 对象不存在
            return !"NoSuchKey".equals(e.errorResponse().code());
        } catch (Exception e) {
            throw new IOException("MinIO stat 失败: " + key, e);
        }
    }

    @Override
    public String createDownloadUrl(String key, String contentType, String downloadName) throws Exception {
        try {
            return client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(io.minio.http.Method.GET)
                    .bucket(bucket)
                    .object(key)
                    .expiry(7, TimeUnit.DAYS)
                    .build());
        } catch (Exception e) {
            throw new Exception("生成 MinIO 预签名 URL 失败: " + key, e);
        }
    }

    @Override
    public String describe() {
        return "MinIO 对象存储（endpoint=" + endpoint + ", bucket=" + bucket + "）";
    }
}
