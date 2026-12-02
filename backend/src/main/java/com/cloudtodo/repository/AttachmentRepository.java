package com.cloudtodo.repository;

import com.cloudtodo.entity.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 附件数据访问接口。附件归属任务与用户双重归属，权限校验通过任务的用户间接完成。
 */
public interface AttachmentRepository extends JpaRepository<Attachment, Long> {

    Optional<Attachment> findByExternalId(String externalId);

    /** 任务的可见附件列表（按上传时间正序） */
    List<Attachment> findByTaskIdAndDeletedFalseOrderByCreateTimeAsc(Long taskId);

    /** 批量查多个任务的可见附件（任务列表页统计附件数用） */
    List<Attachment> findByTaskIdInAndDeletedFalse(List<Long> taskIds);

    /** 任务的全部附件（含软删除，彻底删除任务时清理物理文件用） */
    List<Attachment> findByTaskId(Long taskId);

    /** 按 id + 任务所属用户查找（权限校验一体完成） */
    Optional<Attachment> findByExternalIdAndTaskUserExternalId(String id, String userId);

    /** 增量同步：updatedAt 晚于 since 的全部附件（含软删除） */
    List<Attachment> findByUserExternalIdAndUpdateTimeAfter(String userId, LocalDateTime since);
}
