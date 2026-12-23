package com.cloudtodo.commercial.config;

import com.cloudtodo.commercial.entity.UserEntitlement;
import com.cloudtodo.commercial.repository.UserEntitlementRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 存量用户权益回填：V3 建表后，只有「新注册用户」才有 user_entitlements 记录，
 * 老账号查询权益 / 兑换码核销 / 订单结算 / 后台调权都会 404「用户权益记录不存在」。
 *
 * <p>这里在启动时按批补齐（幂等：只处理缺失记录的用户），批次提交避免一次性加载全表。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EntitlementBackfillRunner implements ApplicationRunner {

    private static final int BATCH_SIZE = 200;

    private final EntityManager entityManager;
    private final UserEntitlementRepository entitlementRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int created = 0;
        while (true) {
            // User.getId() 返回对外 UUID，与 user_entitlements.user_id 语义一致
            List<String> pendingUserIds = entityManager.createQuery(
                            "select u.externalId from User u where u.deleted = false and not exists ("
                                    + " select 1 from UserEntitlement e"
                                    + " where e.userId = u.externalId and e.deleted = false)",
                            String.class)
                    .setMaxResults(BATCH_SIZE)
                    .getResultList();
            if (pendingUserIds.isEmpty()) {
                break;
            }
            for (String userId : pendingUserIds) {
                entitlementRepository.save(UserEntitlement.builder()
                        .userId(userId)
                        .proLifetime(false)
                        .build());
            }
            // 刷新后下一轮查询才能看到已插入行，保证循环收敛
            entitlementRepository.flush();
            created += pendingUserIds.size();
        }
        if (created > 0) {
            log.info("存量用户权益回填完成 count={}（免费权益默认：非 Pro、无云扩容）", created);
        }
    }
}
