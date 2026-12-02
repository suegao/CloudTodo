package com.cloudtodo.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 任务（对应微软 To Do 的任务项）。
 * 支持：截止日期、任务起止时间、提醒时间、重要(星标)、我的一天、完成状态、重复规则、步骤子清单、标签。
 */
@Entity
@Table(name = "todo_tasks", indexes = {
        @Index(name = "idx_TodoTask_idx01", columnList = "user_id, update_time"),
        @Index(name = "idx_TodoTask_idx02", columnList = "user_id, completed"),
        @Index(name = "idx_TodoTask_idx03", columnList = "user_id, priority")
}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_todo_tasks_repeat_source_id", columnNames = "repeat_source_id")
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class TodoTask extends BaseEntity {

    /** 所属用户（数据按用户隔离的归属方） */
    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 所属清单，可为空（未归类任务） */
    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "list_id")
    private TodoList list;

    /**
     * 任务关联的标签 id 列表（跨清单的用户级标签，一个任务可挂多个）。
     *
     * <p>用元素集合存成 {@code todo_task_tag_rel(task_id, tag_id)} 关联表，
     * 标签本身没有自身属性，引用随任务的 updatedAt 一起参与同步的 LWW 判定；
     * 标签被软删除时引用保留，读取时按标签的 deleted 标记过滤。
     */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "todo_task_tag_rel", joinColumns = @JoinColumn(name = "task_id"))
    @Column(name = "tag_id")
    @Builder.Default
    private List<Long> tagIds = new ArrayList<>();

    /** 任务标题 */
    @Column(name = "title", nullable = false, length = 255)
    private String title;

    /** 备注（富文本纯文本，最长 4000 字符），可空 */
    @Column(length = 4000, name = "notes")
    private String notes;

    /** 截止日期（本地日期） */
    @Column(name = "due_date")
    private LocalDate dueDate;

    /** 任务开始时间（当天的时刻，可空 = 全天任务；与 dueEndTime 构成时间区间） */
    @Column(name = "due_time")
    private LocalTime dueTime;

    /** 任务结束时间（可空 = 无时长，仅起始时刻） */
    @Column(name = "due_end_time")
    private LocalTime dueEndTime;

    /** 提醒时间（本地日期时间） */
    @Column(name = "reminder_at")
    private LocalDateTime reminderAt;

    /** 重要（星标），由 priority=HIGH 派生并保持兼容 */
    @Column(name = "important", nullable = false)
    @lombok.Builder.Default
    private Boolean important = false;

    /** 任务优先级（字符串存储） */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, columnDefinition = "varchar(16) default 'NONE' not null")
    @Builder.Default
    private Priority priority = Priority.NONE;

    /** 加入“我的一天”的日期；为 null 表示不在我的一天中 */
    @Column(name = "my_day_date")
    private LocalDate myDayDate;

    /** 是否已完成 */
    @Column(name = "completed", nullable = false)
    @lombok.Builder.Default
    private Boolean completed = false;

    /** 完成时间（服务端时间）；未完成为 null */
    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    /** 重复规则类型 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, name = "repeat_type")
    @lombok.Builder.Default
    private RepeatType repeatType = RepeatType.NONE;

    /** 重复间隔，如每 N 天/周/月/年 */
    @Column(name = "repeat_interval", nullable = false)
    private int repeatInterval;

    /** 自定义重复星期（逗号分隔 ISO 星期 1=周一 ... 7=周日），空表示按旧周期规则 */
    @Column(length = 32, name = "repeat_weekdays")
    private String repeatWeekdays;

    /** 每月指定日（1-31），空表示沿用截止日期所在日 */
    @Column(name = "repeat_day_of_month")
    private Integer repeatDayOfMonth;

    /** 重复结束日期（含当天），空表示不限制 */
    @Column(name = "repeat_until")
    private LocalDate repeatUntil;

    /** 重复总出现次数（含当前这一次），空表示不限制 */
    @Column(name = "repeat_count")
    private Integer repeatCount;

    /** 当前第几次出现，从 1 开始 */
    @Column(nullable = false)
    @Builder.Default
    private int repeatOccurrence = 1;

    /** 生成当前任务的来源任务 id；同一来源最多生成一次，用于完成幂等 */
    @Column(length = 36, name = "repeat_source_id")
    private Long repeatSourceId;

    /** 手动排序权重 */
    @Column(name = "sort_order")
    private Double sortOrder;

    /** 已彻底清除标记：回收站「彻底删除」后置位，数据保留但不再出现在回收站、不可恢复 */
    @Column(name = "purged", nullable = false)
    @lombok.Builder.Default
    private Boolean purged = false;

    @PrePersist
    void prePersistDefaults() {
        if (priority == null) {
            priority = Priority.NONE;
        }
        if (repeatType == null) {
            repeatType = RepeatType.NONE;
        }
        if (repeatInterval <= 0) {
            repeatInterval = 1;
        }
        if (repeatOccurrence <= 0) {
            repeatOccurrence = 1;
        }
    }
}
