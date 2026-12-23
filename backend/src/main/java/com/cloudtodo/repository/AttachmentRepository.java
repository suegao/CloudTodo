package com.cloudtodo.repository;

import com.cloudtodo.entity.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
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

    /** 汇总单个用户未删除附件总字节数（存储配额校验） */
    @Query("select coalesce(sum(a.size), 0) from Attachment a where a.user.externalId = :userId and a.deleted = false")
    long sumSizeByUserExternalIdAndDeletedFalse(@Param("userId") String userId);

    /** 批量汇总多个用户未删除附件总字节数（管理后台列表用） */
    @Query("select a.user.externalId, coalesce(sum(a.size), 0) from Attachment a "
            + "where a.user.externalId in :userIds and a.deleted = false group by a.user.externalId")
    List<Object[]> sumSizeByUserExternalIdsAndDeletedFalse(@Param("userIds") Collection<String> userIds);

    /** 汇总全站未删除附件总字节数（看板用） */
    @Query("select coalesce(sum(a.size), 0) from Attachment a where a.deleted = false")
    long sumTotalActiveStorageBytes();
}
