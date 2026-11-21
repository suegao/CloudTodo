package com.cloudtodo.entity;

/**
 * 重复规则类型（对应微软 To Do 的“重复”）。
 */
public enum RepeatType {
    /** 不重复 */
    NONE,
    /** 每天重复 */
    DAILY,
    /** 每周重复 */
    WEEKLY,
    /** 每月重复 */
    MONTHLY,
    /** 每年重复 */
    YEARLY
}
