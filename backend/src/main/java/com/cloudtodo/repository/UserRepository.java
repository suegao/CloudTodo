package com.cloudtodo.repository;

import com.cloudtodo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 用户账号数据访问接口。
 */
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByExternalId(String externalId);

    /** 按登录邮箱查找用户（登录用） */
    Optional<User> findByEmail(String email);

    /** 邮箱是否已注册（注册查重用） */
    boolean existsByEmail(String email);
}
