package com.cloudtodo.repository;

import com.cloudtodo.entity.FocusSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** 专注记录数据访问；查询均按用户隔离，同步查询包含软删除记录。 */
public interface FocusSessionRepository extends JpaRepository<FocusSession, Long> {

    Optional<FocusSession> findByExternalId(String externalId);

    Optional<FocusSession> findByExternalIdAndUserExternalId(String id, String userId);

    @Query("""
            select f from FocusSession f left join f.task t
            where f.user.id = :userId and f.deleted = false
              and f.focusDate between :from and :to
              and (:taskId is null or t.externalId = :taskId)
            order by f.startedAt desc
            """)
    List<FocusSession> findForUser(@Param("userId") Long userId,
                                   @Param("from") LocalDate from,
                                   @Param("to") LocalDate to,
                                   @Param("taskId") String taskId);

    List<FocusSession> findByUserExternalIdAndUpdateTimeAfter(String userId, LocalDateTime since);
}
