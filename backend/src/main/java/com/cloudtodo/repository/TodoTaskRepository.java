package com.cloudtodo.repository;

import com.cloudtodo.entity.TodoTask;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TodoTaskRepository extends JpaRepository<TodoTask, String> {

    /**
     * 微软 To Do 风格的智能视图查询：
     * 我的一天 / 重要 / 已计划 / 全部 / 已完成 / 指定清单 / 关键字搜索。
     */
    @Query("""
            select t from TodoTask t
            where t.user.id = :userId and t.deleted = false
              and (:listId is null or t.list.id = :listId)
              and (:importantOnly = false or t.important = true)
              and (:myDayOnly = false or (t.myDayDate = :today or (t.dueDate is not null and t.dueDate <= :today)))
              and (:plannedOnly = false or t.dueDate is not null)
              and (:completed is null or t.completed = :completed)
              and (:keyword is null or lower(t.title) like lower(concat('%', :keyword, '%')))
            order by t.completed asc, t.important desc,
                     t.dueDate asc nulls last,
                     coalesce(t.sortOrder, 1000000.0) asc, t.createdAt asc
            """)
    List<TodoTask> findForView(String userId, String listId, boolean importantOnly, boolean myDayOnly,
                               boolean plannedOnly, Boolean completed, LocalDate today, String keyword);

    Optional<TodoTask> findByIdAndUserId(String id, String userId);

    /** 回收站：已删除且未彻底清除的任务 */
    List<TodoTask> findByUserIdAndDeletedTrueAndPurgedFalseOrderByUpdatedAtDesc(String userId);

    /** 我的一天“建议”：未完成、今天未加入我的一天、且(重要 或 截止日期已到) */
    @Query("""
            select t from TodoTask t
            where t.user.id = :userId and t.deleted = false and t.completed = false
              and (t.myDayDate is null or t.myDayDate <> :today)
              and (t.important = true or (t.dueDate is not null and t.dueDate <= :today))
            order by t.dueDate asc nulls last, t.important desc, t.createdAt asc
            """)
    List<TodoTask> findSuggestions(String userId, LocalDate today);

    List<TodoTask> findByUserIdAndUpdatedAtAfter(String userId, Instant since);

    /** 已完成任务视图（“已完成”列表） */
    List<TodoTask> findByUserIdAndCompletedTrueAndDeletedFalseOrderByCompletedAtDesc(String userId);

    @Query("select t from TodoTask t where t.user.id = :userId and t.completed = true and t.deleted = false")
    List<TodoTask> findCompletedForUser(String userId);
}
