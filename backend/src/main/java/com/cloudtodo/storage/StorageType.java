package com.cloudtodo.storage;

/**
 * 存储类型枚举：本地磁盘 / MinIO 对象存储。
 */
public enum StorageType {
    /** 本地磁盘存储 */
    LOCAL,
    /** MinIO 对象存储 */
    MINIO
}
