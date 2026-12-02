package com.cloudtodo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 习惯每日打卡；同一习惯同一天只有一条记录，取消打卡更新为 completed=false。 */
@Entity
@Table(name = "habit_checkins", indexes = {
        @Index(name = "idx_habit_checkin_idx01", columnList = "user_id, update_time"),
        @Index(name = "idx_habit_checkin_idx02", columnList = "habit_id, checkin_date")
}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_habit_checkins_habit_date", columnNames = {"habit_id", "checkin_date"})
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class HabitCheckin extends BaseEntity {

    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "habit_id", nullable = false)
    private Habit habit;

    @Column(name = "checkin_date", nullable = false)
    private LocalDate checkinDate;

    @Column(name = "completed", nullable = false)
    @lombok.Builder.Default
    private Boolean completed = false;

    /** 最近一次打卡时间（UTC）；取消打卡后置空。 */
    @Column(name = "checked_at")
    private LocalDateTime checkedAt;
}
