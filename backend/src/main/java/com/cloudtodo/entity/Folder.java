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
 * 清单分组（文件夹）。清单可归入分组，删除分组后清单变为未分组。
 */
@Entity
@Table(name = "todo_folders", indexes = @Index(name = "idx_Folder_idx01", columnList = "user_id, update_time"))
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class Folder extends BaseEntity {

    /** 所属用户（数据按用户隔离的归属方） */
    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 分组名称 */
    @Column(name = "name", nullable = false, length = 128)
    private String name;

    /** 分组排序权重 */
    @Column(name = "sort_order")
    private Double sortOrder;
}
