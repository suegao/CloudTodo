package com.cloudtodo.repository;

import com.cloudtodo.entity.HabitCheckin;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** 习惯打卡数据访问；同一习惯同一天由唯一约束保证只有一条记录。 */
public interface HabitCheckinRepository extends JpaRepository<HabitCheckin, Long> {

    Optional<HabitCheckin> findByExternalId(String externalId);

    Optional<HabitCheckin> findByExternalIdAndUserExternalId(String id, String userId);

    Optional<HabitCheckin> findByHabitExternalIdAndCheckinDate(String habitId, LocalDate checkinDate);

    List<HabitCheckin> findByHabitExternalIdAndDeletedFalseOrderByCheckinDateAsc(String habitId);

    List<HabitCheckin> findByUserExternalIdAndUpdateTimeAfter(String userId, LocalDateTime since);
}
