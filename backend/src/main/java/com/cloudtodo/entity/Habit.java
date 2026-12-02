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

/** 每日习惯；归档后保留历史但不再出现在今日列表。 */
@Entity
@Table(name = "habits", indexes = {
        @Index(name = "idx_habit_idx01", columnList = "user_id, update_time"),
        @Index(name = "idx_habit_idx02", columnList = "user_id, archived")
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class Habit extends BaseEntity {

    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "icon", length = 32)
    private String icon;

    @Column(name = "color", length = 16)
    private String color;

    @Column(name = "archived", nullable = false)
    @lombok.Builder.Default
    private Boolean archived = false;
}
