package com.cloudtodo.entity;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** 独立 H2 内存库执行 Flyway V1 后由 Hibernate validate 校验实体与规范 DDL 一致。 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:dual_id_validation;DB_CLOSE_DELAY=-1",
        "spring.flyway.enabled=true",
        "spring.flyway.locations=classpath:db/migration/h2",
        "spring.flyway.table=flyway_schema_history_dual_id_validation",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
class FlywayMigrationTest {
    @Autowired
    private Flyway flyway;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void h2SchemaMigratesAndValidates() {
        assertEquals(0, flyway.info().pending().length);
        assertEquals(1, flyway.info().applied().length);
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from information_schema.columns where table_name='TODO_TASKS' and column_name='PURGED'", Integer.class));
        assertEquals(2, jdbcTemplate.queryForObject(
                "select count(*) from information_schema.columns where table_name='TODO_TASK_TAG_REL'", Integer.class));
    }
}
