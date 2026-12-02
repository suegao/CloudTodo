package com.cloudtodo.repository;

import com.cloudtodo.entity.Priority;
import com.cloudtodo.entity.TodoTask;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 任务数据访问接口。所有查询均带 userId 条件（数据按用户隔离），
 * 增量同步查询统一以 updatedAt 水位线过滤。
 */
public interface TodoTaskRepository extends JpaRepository<TodoTask, Long> {

    Optional<TodoTask> findByExternalId(String externalId);

    boolean existsByExternalId(String externalId);

    /**
     * 微软 To Do 风格的智能视图查询：
     * 我的一天 / 重要 / 已计划 / 全部 / 已完成 / 指定清单 / 指定标签 / 关键字搜索。
     */
    @Query("""
            select t from TodoTask t left join t.list l
            where t.user.id = :userId and t.deleted = false
              and (:listId is null or l.externalId = :listId)
              and (:tagId is null or exists (select 1 from TodoTask t2 join t2.tagIds tg where t2 = t and tg = (select tag.id from Tag tag where tag.externalId = :tagId)))
              and (:priority is null or t.priority = :priority)
              and (:importantOnly = false or t.important = true)
              and (:myDayOnly = false or (t.myDayDate = :today or (t.dueDate is not null and t.dueDate <= :today)))
              and (:plannedOnly = false or t.dueDate is not null)
              and (:completed is null or t.completed = :completed)
              and (:from is null or t.dueDate >= :from)
              and (:to is null or t.dueDate <= :to)
              and (:keyword is null or lower(t.title) like lower(concat('%', :keyword, '%')) escape '!'
                   or (t.notes is not null and lower(t.notes) like lower(concat('%', :keyword, '%')) escape '!'))
            order by t.completed asc, t.important desc,
                     t.dueDate asc nulls last,
                     coalesce(t.sortOrder, 1000000.0) asc, t.createTime asc
            """)
    List<TodoTask> findForView(@Param("userId") Long userId, @Param("listId") String listId, @Param("tagId") String tagId, @Param("priority") Priority priority,
                               @Param("importantOnly") boolean importantOnly, @Param("myDayOnly") boolean myDayOnly,
                               @Param("plannedOnly") boolean plannedOnly, @Param("completed") Boolean completed, @Param("from") LocalDate from, @Param("to") LocalDate to,
                               @Param("today") LocalDate today, @Param("keyword") String keyword);

    /** 按 id + 所属用户精确查找（权限校验一体完成，查不到或非本人都返回 empty） */
    Optional<TodoTask> findByExternalIdAndUserExternalId(String id, String userId);

    /** 悲观锁读取任务行，供完成态转换与 sync LWW 更新使用 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TodoTask t where t.externalId = :id")
    Optional<TodoTask> findByExternalIdForUpdate(@Param("id") String id);

    /** 同一重复来源最多允许一个下一次任务 */
    boolean existsByRepeatSourceId(Long repeatSourceId);

    /** 查询某一来源生成的下一次任务（测试与幂等校验） */
    List<TodoTask> findByRepeatSourceId(Long repeatSourceId);

    /** 回收站：已删除且未彻底清除的任务 */
    List<TodoTask> findByUserExternalIdAndDeletedTrueAndPurgedFalseOrderByUpdateTimeDesc(String userId);

    /** 我的一天“建议”：未完成、今天未加入我的一天、且(重要 或 截止日期已到) */
    @Query("""
            select t from TodoTask t left join t.list l
            where t.user.id = :userId and t.deleted = false and t.completed = false
              and (t.myDayDate is null or t.myDayDate <> :today)
              and (t.important = true or (t.dueDate is not null and t.dueDate <= :today))
            order by t.dueDate asc nulls last, t.important desc, t.createTime asc
            """)
    List<TodoTask> findSuggestions(@Param("userId") Long userId, @Param("today") LocalDate today);

    /** 增量同步：updatedAt 晚于 since 的全部任务（含软删除，客户端据此同步删除） */
    List<TodoTask> findByUserExternalIdAndUpdateTimeAfter(String userId, LocalDateTime since);

    /** 日历视图：截止日期落在 [from, to] 区间内，并应用清单/标签/优先级/关键字/完成状态过滤 */
    @Query("""
            select t from TodoTask t left join t.list l
            where t.user.id = :userId and t.deleted = false
              and t.dueDate between :from and :to
              and (:listId is null or l.externalId = :listId)
              and (:tagId is null or exists (select 1 from TodoTask t2 join t2.tagIds tg where t2 = t and tg = (select tag.id from Tag tag where tag.externalId = :tagId)))
              and (:priority is null or t.priority = :priority)
              and (:completed is null or t.completed = :completed)
              and (:keyword is null or lower(t.title) like lower(concat('%', :keyword, '%')) escape '!'
                   or (t.notes is not null and lower(t.notes) like lower(concat('%', :keyword, '%')) escape '!'))
            order by t.dueDate asc, t.dueTime asc nulls last, t.createTime asc
            """)
    List<TodoTask> findForCalendar(@Param("userId") Long userId, @Param("from") LocalDate from, @Param("to") LocalDate to, @Param("listId") String listId,
                                   @Param("tagId") String tagId, @Param("priority") Priority priority, @Param("completed") Boolean completed, @Param("keyword") String keyword);

    /** 批量操作用：当前用户未删除的任务 */
    List<TodoTask> findByUserExternalIdAndExternalIdInAndDeletedFalse(String userId, List<String> ids);

    /** 删除清单时解除其全部任务引用（含已删除记录，保证同步快照一致） */
    List<TodoTask> findByUserExternalIdAndListExternalId(String userId, String listId);

    /** 已完成任务视图（“已完成”列表） */
    List<TodoTask> findByUserExternalIdAndCompletedTrueAndDeletedFalseOrderByCompletedAtDesc(String userId);

    /**
     * 批量装载任务的标签引用（避免逐个任务懒加载造成的 N+1，与步骤的批量装载同思路）。
     *
     * @return 每行两个元素：任务 id、标签 id；无标签的任务不会出现在结果里
     */
    @Query("select t.id, tg from TodoTask t join t.tagIds tg where t.id in :taskIds")
    List<Object[]> findTagIdsByTaskIds(List<Long> taskIds);

    /** 查询单个任务的标签引用（供事务外读取，避免懒加载） */
    @Query("select tg from TodoTask t join t.tagIds tg where t.id = :taskId")
    List<Long> findTagIdsByTaskId(Long taskId);

    /** 全量已完成任务（供彻底清除完成项等批量操作使用） */
    @Query("select t from TodoTask t where t.user.externalId = :userId and t.completed = true and t.deleted = false")
    List<TodoTask> findCompletedForUser(String userId);
}
