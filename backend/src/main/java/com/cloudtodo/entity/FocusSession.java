package com.cloudtodo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 已结束的专注记录；活动计时器由客户端本地维护，不参与同步。 */
@Entity
@Table(name = "focus_sessions", indexes = {
        @Index(name = "idx_focus_session_idx01", columnList = "user_id, update_time"),
        @Index(name = "idx_focus_session_idx02", columnList = "user_id, focus_date"),
        @Index(name = "idx_focus_session_idx03", columnList = "task_id")
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class FocusSession extends BaseEntity {

    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 可选关联任务；任务后续删除/彻底清除时仍保留本条历史。 */
    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "task_id")
    private TodoTask task;

    /** 记录时的任务标题快照，避免任务改名或删除后历史失去上下文。 */
    @Column(name = "task_title", nullable = false, length = 255)
    private String taskTitle;

    /** 客户端本地日期，用于按日统计。 */
    @Column(name = "focus_date", nullable = false)
    private LocalDate focusDate;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "ended_at", nullable = false)
    private LocalDateTime endedAt;

    @Column(name = "planned_duration_seconds", nullable = false)
    private int plannedDurationSeconds;

    @Column(name = "actual_duration_seconds", nullable = false)
    private int actualDurationSeconds;

    /** 专注状态；字段名不能叫 status —— BaseEntity 已有同名 Boolean 状态列（del/status 为通用审计位）。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "focus_status", nullable = false, length = 16)
    private FocusStatus focusStatus;
}
