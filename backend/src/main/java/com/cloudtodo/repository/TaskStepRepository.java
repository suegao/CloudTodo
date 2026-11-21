package com.cloudtodo.repository;

import com.cloudtodo.entity.TaskStep;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 任务步骤数据访问接口。步骤经任务间接归属用户，权限校验通过 task.user 完成。
 */
public interface TaskStepRepository extends JpaRepository<TaskStep, String> {

    /** 任务的可见步骤列表（按排序权重正序） */
    List<TaskStep> findByTaskIdAndDeletedFalseOrderBySortOrderAscCreatedAtAsc(String taskId);

    /** 任务的全部步骤（含软删除，同步时整体替换用） */
    List<TaskStep> findByTaskId(String taskId);

    /** 批量查多个任务的可见步骤（任务列表内联返回用） */
    List<TaskStep> findByTaskIdInAndDeletedFalse(List<String> taskIds);

    /** 批量查多个任务的全部步骤（含软删除，同步内联用） */
    List<TaskStep> findByTaskIdIn(List<String> taskIds);

    /** 按 id + 步骤所属任务的用户查找（权限校验一体完成） */
    Optional<TaskStep> findByIdAndTaskUserId(String id, String userId);

    /** 增量同步：updatedAt 晚于 since 的全部步骤（含软删除） */
    List<TaskStep> findByTaskUserIdAndUpdatedAtAfter(String userId, Instant since);
}
