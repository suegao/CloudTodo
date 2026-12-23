package com.cloudtodo.audit;

import com.cloudtodo.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * 后台敏感操作审计流水（谁在什么时间对哪个对象做了什么）。
 * 仅追加不修改：退款、补单、调权、封禁、License 吊销、兑换码作废等动作必须留痕。
 */
@Entity
@Table(name = "admin_audit_logs", indexes = {
        @Index(name = "idx_audit_logs_target", columnList = "target_type, target_id"),
        @Index(name = "idx_audit_logs_create_time", columnList = "create_time")
})
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class AuditLog extends BaseEntity {

    /** 操作者类型：ADMIN / USER / SYSTEM */
    @Column(name = "actor_type", nullable = false, length = 16)
    private String actorType;

    /** 操作者对外 ID（管理员或用户 UUID） */
    @Column(name = "actor_id", length = 50)
    private String actorId;

    /** 操作者名称（管理员用户名 / 用户邮箱） */
    @Column(name = "actor_name", length = 128)
    private String actorName;

    /** 动作标识，如 ORDER_REFUND / USER_DISABLE / LICENSE_REVOKE */
    @Column(name = "audit_action", nullable = false, length = 64)
    private String action;

    /** 目标对象类型，如 ORDER / USER / LICENSE / REDEEM_CODE / PRODUCT */
    @Column(name = "target_type", length = 32)
    private String targetType;

    /** 目标对象对外 ID */
    @Column(name = "target_id", length = 64)
    private String targetId;

    /** 变更详情（金额、前后状态、备注等），长度受限避免拖垮日志表 */
    @Column(name = "detail", length = 1024)
    private String detail;

    /** 请求来源 IP */
    @Column(name = "client_ip", length = 64)
    private String clientIp;
}
