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

    private Local local = new Local();

    private Minio minio = new Minio();

    @Getter
    @Setter
    public static class Local {
        /** 本地存储根目录 */
        private String rootPath = "./data/uploads";
    }

    @Getter
    @Setter
    public static class Minio {
        private String endpoint = "http://127.0.0.1:9000";
        private String accessKey = "minioadmin";
        private String secretKey = "minioadmin";
        private String bucket = "cloudtodo";
    }
}
