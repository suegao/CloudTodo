package com.cloudtodo.repository;

import com.cloudtodo.entity.HabitCheckin;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    /**
     * 按用户/习惯/日期区间检索未删除打卡（MCP 与统计用）。
     * 全部条件可空：habitId 为空表示该用户全部习惯，from/to 为空表示不限区间。
     */
    @Query("""
            select c from HabitCheckin c
            where c.user.id = :userId and c.deleted = false
              and (:habitId is null or c.habit.externalId = :habitId)
              and (:from is null or c.checkinDate >= :from)
              and (:to is null or c.checkinDate <= :to)
              and (:completedOnly = false or c.completed = true)
            order by c.checkinDate asc, c.id asc
            """)
    List<HabitCheckin> searchForUser(@Param("userId") Long userId,
                                    @Param("habitId") String habitId,
                                    @Param("from") LocalDate from,
                                    @Param("to") LocalDate to,
                                    @Param("completedOnly") boolean completedOnly);
}
