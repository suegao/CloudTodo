package com.cloudtodo.repository;

import com.cloudtodo.entity.ApiKey;
import com.cloudtodo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/**
 * MCP API Key 数据访问接口。认证按 key_hash 唯一索引查询，Key 吊销为软删除。
 */
public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {

    Optional<ApiKey> findByExternalId(String externalId);

    /** join fetch user：认证路径在过滤器事务外需要完整的 User 实体；已吊销（软删除）的 Key 不参与认证 */
    @Query("select k from ApiKey k join fetch k.user where k.keyHash = :keyHash and k.deleted = false")
    Optional<ApiKey> findByKeyHashAndDeletedFalse(String keyHash);

    /** 用户的 Key 列表（新建在前） */
    List<ApiKey> findByUserAndDeletedFalseOrderByCreateTimeDesc(User user);

    /** 用户的 Key 数量（创建上限校验用） */
    long countByUserAndDeletedFalse(User user);

    /** 按 id + 所属用户精确查找（吊销时权限校验用） */
    Optional<ApiKey> findByExternalIdAndUser(String id, User user);
}
