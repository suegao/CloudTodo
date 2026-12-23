package com.cloudtodo;

import com.cloudtodo.commercial.config.FallbackProductSeedRunner;
import com.cloudtodo.commercial.entity.Product;
import com.cloudtodo.commercial.repository.ProductRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证 H2 Flyway V1 -> V4 迁移与 Hibernate ddl-auto=validate 严格匹配，
 * 覆盖内置 SKU 种子与商业化/管理后台/审计表结构。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flyway_v4_verify;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true",
        "spring.flyway.locations=classpath:db/migration/h2",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class FlywayMigrationTest {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Flyway flyway;

    @Test
    void h2V1ToV4MigrationAndSeedProductsSucceed() {
        assertEquals(0, flyway.info().pending().length, "不应存在待执行迁移");
        assertEquals(4, flyway.info().applied().length, "V1~V4 应全部执行完成");

        List<Product> products = productRepository.findByDeletedFalseOrderByCreateTimeAsc();
        assertEquals(2, products.size(), "V3 迁移应内置 2 个初始 SKU");
        assertTrue(productRepository.findByCodeAndDeletedFalse(FallbackProductSeedRunner.SKU_LIFETIME_PRO).isPresent());
        assertTrue(productRepository.findByCodeAndDeletedFalse(FallbackProductSeedRunner.SKU_CLOUD_1Y_5G).isPresent());

        // 商业化 + 管理后台 + 审计共 7 张表
        for (String table : new String[]{"ADMIN_USERS", "PRODUCTS", "ORDERS", "USER_ENTITLEMENTS",
                "LICENSES", "REDEEM_CODES", "ADMIN_AUDIT_LOGS"}) {
            assertEquals(1, jdbcTemplate.queryForObject(
                            "select count(*) from information_schema.tables where table_name = ?", Integer.class, table),
                    "缺少表: " + table);
        }
    }
}
