package com.cloudtodo.commercial.repository;

import com.cloudtodo.commercial.entity.UserEntitlement;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserEntitlementRepository extends JpaRepository<UserEntitlement, Long> {

    Optional<UserEntitlement> findByUserIdAndDeletedFalse(String userId);

    /** 轻量判定：只取 pro_lifetime 标量，避免每个 MCP 请求都加载整行权益实体 */
    @Query("select e.proLifetime from UserEntitlement e where e.userId = :userId and e.deleted = false")
    Optional<Boolean> findProLifetimeByUserId(@Param("userId") String userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from UserEntitlement e where e.userId = :userId and e.deleted = false")
    Optional<UserEntitlement> findByUserIdForUpdate(@Param("userId") String userId);

    List<UserEntitlement> findByUserIdInAndDeletedFalse(Collection<String> userIds);

    long countByProLifetimeTrueAndDeletedFalse();

    @Query("select count(e) from UserEntitlement e "
            + "where e.cloudExpireAt is not null and e.cloudExpireAt > :now and e.deleted = false")
    long countActiveCloudUsers(@Param("now") LocalDateTime now);
}
