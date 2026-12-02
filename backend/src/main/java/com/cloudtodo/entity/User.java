package com.cloudtodo.entity;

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
 * 用户账号。id 为客户端可生成的 UUID 字符串，便于离线创建后同步。
 * 注册建号无认证上下文，审计字段默认填充 SYSTEM。
 */
@Entity
@Table(name = "users", indexes = @Index(name = "ux_idx_User_idx01", columnList = "email", unique = true))
@Getter
@Setter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@AllArgsConstructor
@SuperBuilder
public class User extends BaseEntity {

    /** 登录邮箱（唯一） */
    @Column(nullable = false, unique = true, name = "email", length = 255)
    private String email;

    /** BCrypt 密码哈希，明文不落库 */
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    /** 显示昵称，可空（为空时前端取邮箱前缀展示） */
    @Column(name = "display_name", length = 255)
    private String displayName;
}
