package com.cloudtodo.audit;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    List<AuditLog> findTop50ByDeletedFalseOrderByCreateTimeDesc();

    List<AuditLog> findByTargetTypeAndTargetIdAndDeletedFalseOrderByCreateTimeDesc(String targetType, String targetId);
}
