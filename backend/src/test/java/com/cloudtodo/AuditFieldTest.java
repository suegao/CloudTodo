package com.cloudtodo;

import com.cloudtodo.entity.BaseEntity;
import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.entity.User;
import com.cloudtodo.repository.TodoTaskRepository;
import com.cloudtodo.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 审计字段填充验证：
 * - 注册建号等系统写库（无认证上下文）→ createdBy/updatedBy 默认 SYSTEM；
 * - 业务创建/更新 → createdBy/updatedBy 为当前登录用户 ID，createdAt 不被更新覆盖；
 * - 审计字段仅落库，不出现在 REST 响应中。
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuditFieldTest extends ApiTestBase {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private TodoTaskRepository taskRepository;

    @Test
    void registerFillsSystemAsAuditor() throws Exception {
        String email = randomEmail();
        registerAndLogin(email);
        User user = userRepository.findByEmail(email).orElseThrow();
        assertEquals(BaseEntity.SYSTEM, user.getCreatedBy());
        assertEquals(BaseEntity.SYSTEM, user.getUpdatedBy());
        assertFalse(user.getDeleted());
    }

    @Test
    void businessOpsFillCurrentUserAsAuditor() throws Exception {
        String email = randomEmail();
        String token = registerAndLogin(email);

        String taskId = createTask(token, Map.of("title", "审计任务"));
        User user = userRepository.findByEmail(email).orElseThrow();
        TodoTask task = taskRepository.findByExternalId(taskId).orElseThrow();
        assertEquals(user.getId(), task.getCreatedBy());
        assertEquals(user.getId(), task.getUpdatedBy());
        assertFalse(task.getDeleted());
        LocalDateTime createdAt = task.getCreateTime();

        // 全量更新：updatedBy 仍为当前用户，createdAt 不被覆盖
        mockMvc.perform(put("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("title", "审计任务(改)"))))
                .andExpect(status().isOk())
                // 审计字段仅落库，不出现在响应里
                .andExpect(jsonPath("$.createdBy").doesNotExist())
                .andExpect(jsonPath("$.updatedBy").doesNotExist());
        TodoTask updated = taskRepository.findByExternalId(taskId).orElseThrow();
        assertEquals(user.getId(), updated.getUpdatedBy());
        assertEquals(createdAt, updated.getCreateTime());
    }
}
