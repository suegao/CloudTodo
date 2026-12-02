package com.cloudtodo.repository;

import com.cloudtodo.entity.TodoList;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 清单数据访问接口。所有查询均带 userId 条件（数据按用户隔离）。
 */
public interface TodoListRepository extends JpaRepository<TodoList, Long> {

    Optional<TodoList> findByExternalId(String externalId);

    /** 用户的可见清单列表（最近更新在前） */
    List<TodoList> findByUserExternalIdAndDeletedFalseOrderByUpdateTimeDesc(String userId);

    /** 按 id + 所属用户精确查找（权限校验一体完成） */
    Optional<TodoList> findByExternalIdAndUserExternalId(String id, String userId);

    /** 增量同步：updatedAt 晚于 since 的全部清单（含软删除） */
    List<TodoList> findByUserExternalIdAndUpdateTimeAfter(String userId, java.time.LocalDateTime since);

    /** 删除分组时解除其全部清单引用（含已删除记录） */
    List<TodoList> findByUserExternalIdAndFolderExternalId(String userId, String folderId);
}
