package com.cloudtodo.commercial.entity;

/** 兑换码状态（状态机：UNUSED -> USED；UNUSED -> VOID）。 */
public enum RedeemStatus {
    UNUSED,
    USED,
    VOID
}
