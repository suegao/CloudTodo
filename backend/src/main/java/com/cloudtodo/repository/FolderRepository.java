package com.cloudtodo.repository;

import com.cloudtodo.entity.Folder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 清单分组数据访问接口。所有查询均带 userId 条件（数据按用户隔离）。
 */
public interface FolderRepository extends JpaRepository<Folder, Long> {

    Optional<Folder> findByExternalId(String externalId);

    /** 用户的可见分组列表（按排序权重正序） */
    List<Folder> findByUserExternalIdAndDeletedFalseOrderBySortOrderAscCreateTimeAsc(String userId);

    /** 按 id + 所属用户精确查找（权限校验一体完成） */
    Optional<Folder> findByExternalIdAndUserExternalId(String id, String userId);

    /** 增量同步：updatedAt 晚于 since 的全部分组（含软删除） */
    List<Folder> findByUserExternalIdAndUpdateTimeAfter(String userId, LocalDateTime since);
}
