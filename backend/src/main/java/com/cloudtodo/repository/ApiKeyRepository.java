package com.cloudtodo.repository;

import com.cloudtodo.entity.ApiKey;
import com.cloudtodo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKey, String> {

    /** join fetch user：认证路径在过滤器事务外需要完整的 User 实体 */
    @Query("select k from ApiKey k join fetch k.user where k.keyHash = :keyHash")
    Optional<ApiKey> findByKeyHash(String keyHash);

    List<ApiKey> findByUserOrderByCreatedAtDesc(User user);

    long countByUser(User user);

    Optional<ApiKey> findByIdAndUser(String id, User user);
}
