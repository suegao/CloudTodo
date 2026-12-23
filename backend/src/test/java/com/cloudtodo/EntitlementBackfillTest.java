package com.cloudtodo;

import com.cloudtodo.commercial.config.EntitlementBackfillRunner;
import com.cloudtodo.commercial.entity.UserEntitlement;
import com.cloudtodo.commercial.repository.UserEntitlementRepository;
import com.cloudtodo.entity.User;
import com.cloudtodo.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 存量用户权益回填：模拟 V3 之前的老账号（有用户、无 user_entitlements），
 * 启动回填后必须补齐免费权益，否则老用户查询权益/兑换/结算都会 404。
 */
class EntitlementBackfillTest extends ApiTestBase {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserEntitlementRepository entitlementRepository;

    @Autowired
    private EntitlementBackfillRunner backfillRunner;

    @Test
    void legacyUserWithoutEntitlementGetsFreeEntitlementAfterBackfill() throws Exception {
        String email = randomEmail();
        // 直接落库模拟历史账号：不经过 AuthService.register，因此没有权益记录
        User legacy = userRepository.save(User.builder()
                .email(email)
                .passwordHash("$2a$10$0123456789012345678901234567890123456789012345678901")
                .displayName("历史用户")
                .build());
        assertTrue(entitlementRepository.findByUserIdAndDeletedFalse(legacy.getId()).isEmpty(),
                "构造的历史用户不应有权益记录");

        backfillRunner.run(null);

        UserEntitlement ent = entitlementRepository.findByUserIdAndDeletedFalse(legacy.getId())
                .orElseThrow(() -> new AssertionError("回填后仍缺少权益记录"));
        assertFalse(ent.getProLifetime(), "回填应为免费权益");
        assertEquals(null, ent.getCloudExpireAt(), "回填不应赠送云扩容");

        // 幂等：重复执行不会重复插入（唯一索引 user_id 亦会兜底）
        backfillRunner.run(null);
        assertEquals(1, entitlementRepository.findByUserIdInAndDeletedFalse(java.util.List.of(legacy.getId())).size());
    }
}
