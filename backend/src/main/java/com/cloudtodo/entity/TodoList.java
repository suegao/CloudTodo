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
 * 任务清单（对应微软 To Do 的“列表”，如 工作/购物/个人事务）。
 */
@Entity
@Table(name = "todo_lists", indexes = @Index(columnList = "user_id, updated_at"))
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class TodoList extends BaseEntity {

    /** 所属用户（数据按用户隔离的归属方） */
    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 清单名称 */
    @Column(nullable = false)
    private String name;

    /** 所属分组（文件夹）id，为空表示未分组 */
    @Column(length = 36)
    private String folderId;

    /** 清单主题色（十六进制，如 #2564cf），为空用默认色 */
    @Column(length = 16)
    private String color;

    /** 清单 Emoji 图标，为空用默认图标 */
    @Column(length = 8)
    private String icon;
}
