package com.cloudtodo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * 任务步骤（对应微软 To Do 任务详情里的“添加步骤”子清单）。
 */
@Entity
@Table(name = "task_steps", indexes = @Index(name = "idx_TaskStep_idx01", columnList = "task_id, update_time"))
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class TaskStep extends BaseEntity {

    /** 所属任务 */
    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "task_id", nullable = false)
    private TodoTask task;

    /** 步骤标题 */
    @Column(name = "title", nullable = false, length = 255)
    private String title;

    /** 是否已勾选完成 */
    @Column(name = "completed", nullable = false)
    @lombok.Builder.Default
    private Boolean completed = false;

    /** 手动排序权重 */
    @Column(name = "sort_order")
    private Double sortOrder;
}
