package com.cloudtodo.admin.repository;

import com.cloudtodo.admin.entity.AdminUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AdminUserRepository extends JpaRepository<AdminUser, Long> {

    Optional<AdminUser> findByExternalIdAndDeletedFalse(String externalId);

    Optional<AdminUser> findByUsernameAndDeletedFalse(String username);

    long countByDeletedFalse();
}
