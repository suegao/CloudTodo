package com.cloudtodo.storage;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 附件存储配置（application.yml 中 storage.* 段）。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "storage")
public class StorageProperties {

    /** local | minio，默认 local */
    private String type = "local";

    /** 本地存储配置段（storage.local.*） */
    private Local local = new Local();

    /** MinIO 配置段（storage.minio.*） */
    private Minio minio = new Minio();

    /** 本地存储配置 */
    @Getter
    @Setter
    public static class Local {
        /** 本地存储根目录 */
        private String rootPath = "./data/uploads";
    }

    /** MinIO 对象存储配置 */
    @Getter
    @Setter
    public static class Minio {
        /** MinIO 服务地址（S3 兼容端点） */
        private String endpoint = "http://127.0.0.1:9000";
        /** 访问账号 */
        private String accessKey = "minioadmin";
        /** 访问密钥 */
        private String secretKey = "minioadmin";
        /** 存储桶名（不存在时启动自动创建） */
        private String bucket = "cloudtodo";
    }
}
