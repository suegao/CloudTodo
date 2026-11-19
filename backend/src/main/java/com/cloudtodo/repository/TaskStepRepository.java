package com.cloudtodo.repository;

import com.cloudtodo.entity.TaskStep;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TaskStepRepository extends JpaRepository<TaskStep, String> {

    List<TaskStep> findByTaskIdAndDeletedFalseOrderBySortOrderAscCreatedAtAsc(String taskId);

    List<TaskStep> findByTaskId(String taskId);

    List<TaskStep> findByTaskIdInAndDeletedFalse(List<String> taskIds);

    List<TaskStep> findByTaskIdIn(List<String> taskIds);

    Optional<TaskStep> findByIdAndTaskUserId(String id, String userId);

    List<TaskStep> findByTaskUserIdAndUpdatedAtAfter(String userId, Instant since);
}
