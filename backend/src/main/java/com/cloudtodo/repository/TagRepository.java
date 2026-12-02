package com.cloudtodo.repository;

import com.cloudtodo.entity.Tag;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 标签数据访问接口。所有查询均带 userId 条件（数据按用户隔离），
 * 增量同步查询统一以 updatedAt 水位线过滤。
 */
public interface TagRepository extends JpaRepository<Tag, Long> {

    Optional<Tag> findByExternalId(String externalId);

    /** 当前用户的标签（不含已删除），按更新时间倒序 */
    List<Tag> findByUserExternalIdAndDeletedFalseOrderByUpdateTimeDesc(String userId);

    /** 按 id + 所属用户精确查找（权限校验一体完成，查不到或非本人都返回 empty） */
    Optional<Tag> findByExternalIdAndUserExternalId(String id, String userId);

    /** 同名标签查重（同一用户下标签名唯一，已删除的不算冲突） */
    Optional<Tag> findByUserExternalIdAndNameAndDeletedFalse(String userId, String name);

    /** 批量按 id 查找当前用户的标签（用于任务标签归属校验，过滤已删除） */
    List<Tag> findByUserExternalIdAndExternalIdInAndDeletedFalse(String userId, List<String> ids);

    /** 批量按 id 查找当前用户的标签（含已删除：标签软删后任务侧引用保留） */
    List<Tag> findByUserExternalIdAndExternalIdIn(String userId, List<String> ids);

    /** 增量同步：updatedAt 晚于 since 的全部标签（含软删除，客户端据此同步删除） */
    List<Tag> findByUserExternalIdAndUpdateTimeAfter(String userId, LocalDateTime since);
}
