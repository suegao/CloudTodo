package com.cloudtodo.repository;

import com.cloudtodo.entity.Habit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** 习惯数据访问；查询均按用户隔离，同步查询包含软删除记录。 */
public interface HabitRepository extends JpaRepository<Habit, Long> {

    Optional<Habit> findByExternalId(String externalId);

    Optional<Habit> findByExternalIdAndUserExternalId(String id, String userId);

    List<Habit> findByUserExternalIdAndDeletedFalseOrderByCreateTimeAscExternalIdAsc(String userId);

    List<Habit> findByUserExternalIdAndUpdateTimeAfter(String userId, LocalDateTime since);
}
