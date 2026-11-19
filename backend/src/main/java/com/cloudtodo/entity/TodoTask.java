package com.cloudtodo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 任务（对应微软 To Do 的任务项）。
 * 支持：截止日期、提醒时间、重要(星标)、我的一天、完成状态、重复规则、步骤子清单。
 */
@Entity
@Table(name = "todo_tasks", indexes = {
        @Index(columnList = "user_id, updated_at"),
        @Index(columnList = "user_id, completed"),
        @Index(columnList = "user_id, important")
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class TodoTask {

    @Id
    @Column(length = 36)
    private String id;

    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 所属清单，可为空（未归类任务） */
    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "list_id")
    private TodoList list;

    @Column(nullable = false)
    private String title;

    @Column(length = 4000)
    private String notes;

    /** 截止日期（本地日期） */
    private LocalDate dueDate;

    /** 提醒时间（本地日期时间） */
    private LocalDateTime reminderAt;

    /** 重要（星标） */
    @Column(nullable = false)
    private boolean important;

    /** 加入“我的一天”的日期；为 null 表示不在我的一天中 */
    private LocalDate myDayDate;

    @Column(nullable = false)
    private boolean completed;

    private Instant completedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RepeatType repeatType;

    /** 重复间隔，如每 N 天/周/月/年 */
    @Column(nullable = false)
    private int repeatInterval;

    /** 手动排序权重 */
    private Double sortOrder;

    @Column(nullable = false)
    private boolean deleted;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
        if (repeatType == null) {
            repeatType = RepeatType.NONE;
        }
        if (repeatInterval <= 0) {
            repeatInterval = 1;
        }
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }
}
