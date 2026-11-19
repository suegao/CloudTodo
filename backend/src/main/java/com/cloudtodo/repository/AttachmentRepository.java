package com.cloudtodo.repository;

import com.cloudtodo.entity.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AttachmentRepository extends JpaRepository<Attachment, String> {

    List<Attachment> findByTaskIdAndDeletedFalseOrderByCreatedAtAsc(String taskId);

    List<Attachment> findByTaskIdInAndDeletedFalse(List<String> taskIds);

    List<Attachment> findByTaskId(String taskId);

    Optional<Attachment> findByIdAndTaskUserId(String id, String userId);

    List<Attachment> findByUserIdAndUpdatedAtAfter(String userId, Instant since);
}
