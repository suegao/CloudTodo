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
 * 任务标签（对应滴答清单的「标签」）。
 *
 * <p>标签是**跨清单的用户级**对象：一个任务可同时挂多个标签，
 * 标签本身不归属任何清单。任务侧的引用由 {@link TodoTask#getTagIds()} 承载，
 * 随任务的 updatedAt 一起参与同步的 LWW 判定。
 *
 * <p>删除标签为软删除：任务上保留 tagIds 引用，读取时按 deleted 标记过滤。
 */
@Entity
@Table(name = "tags", indexes = @Index(name = "idx_Tag_idx01", columnList = "user_id, update_time"))
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class Tag extends BaseEntity {

    /** 所属用户（数据按用户隔离的归属方） */
    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 标签名称（同一用户下唯一，最长 64 字符） */
    @Column(nullable = false, length = 64, name = "name")
    private String name;
}
