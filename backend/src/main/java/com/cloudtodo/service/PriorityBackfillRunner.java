package com.cloudtodo.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 旧数据 priority 回填。可重复执行：只把 important=true 且 priority 仍为 NONE/NULL 的旧任务升级为 HIGH，
 * 不覆盖已经显式设置 LOW/MEDIUM/HIGH 的数据。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PriorityBackfillRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int updated = jdbcTemplate.update("""
                update todo_tasks
                set priority = 'HIGH', update_time = current_timestamp
                where important = true and (priority is null or priority = 'NONE')
                """);
        if (updated > 0) {
            log.info("旧任务 priority 回填完成: {} 条 important=true -> HIGH", updated);
        }
    }
}
