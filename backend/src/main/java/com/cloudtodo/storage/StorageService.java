package com.cloudtodo.storage;

import java.io.IOException;
import java.io.InputStream;

/**
 * 附件存储抽象：同一接口支持本地磁盘存储与 MinIO(S3 兼容) 对象存储，
 * 通过配置 storage.type=local|minio 切换。
 */
public interface StorageService {

    /** 当前存储类型 */
    StorageType getType();

    /** 写入文件，key 为全局唯一存储键 */
    void put(String key, InputStream data, long size, String contentType) throws IOException;

    /** 读取文件内容 */
    InputStream get(String key) throws IOException;

    /** 删除文件 */
    void delete(String key) throws IOException;

    /** 判断文件是否存在 */
    boolean exists(String key) throws IOException;

    /**
     * 生成下载地址。
     * 本地存储返回 null（由控制器流式下载）；
     * MinIO 返回预签名 URL（有效期 7 天）。
     */
    String createDownloadUrl(String key, String contentType, String downloadName) throws Exception;

    /** 人类可读的存储模式描述（用于启动日志） */
    String describe();
}
