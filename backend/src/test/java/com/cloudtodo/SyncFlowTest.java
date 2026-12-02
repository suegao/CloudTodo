package com.cloudtodo;

import com.cloudtodo.entity.BaseEntity;
import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.repository.TodoTaskRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 多端同步测试：全量拉取、增量拉取、LWW 冲突、删除传播、审计填充、已清除任务防复活。
 */
@SpringBootTest
@AutoConfigureMockMvc
class SyncFlowTest extends ApiTestBase {

    @Autowired
    private TodoTaskRepository taskRepository;
    @Autowired
    private com.cloudtodo.repository.UserRepository userRepository;
    @Autowired
    private com.cloudtodo.repository.TagRepository tagRepository;

    private String auth() throws Exception {
        return "Bearer " + registerAndLogin();
    }

    private Map<String, Object> listUpsert(String id, String name, boolean deleted, Instant updatedAt) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("deleted", deleted);
        m.put("updatedAt", updatedAt.toString());
        return m;
    }

    private Map<String, Object> taskUpsert(String id, String listId, String title, boolean deleted, Instant updatedAt) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("listId", listId);
        m.put("title", title);
        m.put("notes", null);
        m.put("dueDate", null);
        m.put("reminderAt", null);
        m.put("important", false);
        m.put("myDayDate", null);
        m.put("completed", false);
        m.put("repeatType", "NONE");
        m.put("repeatInterval", 1);
        m.put("sortOrder", null);
        m.put("deleted", deleted);
        m.put("updatedAt", updatedAt.toString());
        return m;
    }

    private Map<String, Object> stepUpsert(String id, String taskId, String title, boolean deleted, Instant updatedAt) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("taskId", taskId);
        m.put("title", title);
        m.put("completed", false);
        m.put("sortOrder", 0);
        m.put("deleted", deleted);
        m.put("updatedAt", updatedAt.toString());
        return m;
    }

    private Map<String, Object> tagUpsert(String id, String name, boolean deleted, Instant updatedAt) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("deleted", deleted);
        m.put("updatedAt", updatedAt.toString());
        return m;
    }

    private String push(String auth, Map<String, Object> body) throws Exception {
        return mockMvc.perform(post("/api/sync/push")
                        .header("Authorization", auth)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    @Test
    void fullPullAfterPush() throws Exception {
        String auth = auth();
        Instant now = Instant.now();
        String listId = UUID.randomUUID().toString();
        String taskId = UUID.randomUUID().toString();
        String stepId = UUID.randomUUID().toString();

        Map<String, Object> task = taskUpsert(taskId, listId, "同步任务", false, now);
        task.put("dueDate", "2099-05-10");
        task.put("dueTime", "09:00");
        task.put("dueEndTime", "11:30");
        push(auth, Map.of(
                "lists", List.of(listUpsert(listId, "同步清单", false, now)),
                "tasks", List.of(task),
                "steps", List.of(stepUpsert(stepId, taskId, "同步步骤", false, now))));

        mockMvc.perform(get("/api/sync/changes?since=epoch").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serverTime").isNotEmpty())
                .andExpect(jsonPath("$.lists[?(@.id == '" + listId + "')]").exists())
                .andExpect(jsonPath("$.tasks[?(@.id == '" + taskId + "')]").exists())
                .andExpect(jsonPath("$.tasks[?(@.id == '" + taskId + "')].dueTime").value("09:00"))
                .andExpect(jsonPath("$.tasks[?(@.id == '" + taskId + "')].dueEndTime").value("11:30"))
                .andExpect(jsonPath("$.tasks[?(@.id == '" + taskId + "')].steps[?(@.id == '" + stepId + "')]").exists())
                .andExpect(jsonPath("$.steps[?(@.id == '" + stepId + "')]").exists());
    }

    @Test
    void lastWriteWinsAndConflict() throws Exception {
        String auth = auth();
        Instant now = Instant.now();
        String listId = UUID.randomUUID().toString();
        String taskId = UUID.randomUUID().toString();

        push(auth, Map.of(
                "lists", List.of(listUpsert(listId, "清单", false, now)),
                "tasks", List.of(taskUpsert(taskId, listId, "原始标题", false, now)),
                "steps", List.of()));

        // 过期时间戳的上报被拒绝（LWW）
        String conflictResp = push(auth, Map.of(
                "lists", List.of(),
                "tasks", List.of(taskUpsert(taskId, listId, "过期标题", false, now.minusSeconds(3600))),
                "steps", List.of()));
        org.junit.jupiter.api.Assertions.assertTrue(
                conflictResp.contains("\"task\"") && conflictResp.contains("\"" + taskId + "\""),
                "应返回 task 冲突: " + conflictResp);

        // 重新拉取，标题未被覆盖
        mockMvc.perform(get("/api/sync/changes?since=epoch").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks[?(@.id == '" + taskId + "')].title").value("原始标题"));

        // 更新时间戳的上报生效
        push(auth, Map.of(
                "lists", List.of(),
                "tasks", List.of(taskUpsert(taskId, listId, "最新标题", false, now.plusSeconds(60))),
                "steps", List.of()));
        mockMvc.perform(get("/api/sync/changes?since=epoch").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks[?(@.id == '" + taskId + "')].title").value("最新标题"));
    }

    @Test
    void deletePropagatesAndIncrementalPull() throws Exception {
        String auth = auth();
        Instant now = Instant.now();
        String listId = UUID.randomUUID().toString();
        String taskId = UUID.randomUUID().toString();

        push(auth, Map.of(
                "lists", List.of(listUpsert(listId, "待删除清单", false, now)),
                "tasks", List.of(taskUpsert(taskId, listId, "待删除任务", false, now)),
                "steps", List.of()));

        // 记录水位线
        String first = mockMvc.perform(get("/api/sync/changes?since=epoch").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String serverTime = objectMapper.readTree(first).get("serverTime").asText();

        // 删除后重新上报
        push(auth, Map.of(
                "lists", List.of(listUpsert(listId, "待删除清单", true, now.plusSeconds(5))),
                "tasks", List.of(taskUpsert(taskId, listId, "待删除任务", true, now.plusSeconds(5))),
                "steps", List.of()));

        // 全量拉取：删除标记传播
        mockMvc.perform(get("/api/sync/changes?since=epoch").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lists[?(@.id == '" + listId + "')].deleted").value(true))
                .andExpect(jsonPath("$.tasks[?(@.id == '" + taskId + "')].deleted").value(true));

        // 增量拉取：since 之后应包含刚才的删除变更
        mockMvc.perform(get("/api/sync/changes?since=" + java.net.URLEncoder.encode(serverTime, "UTF-8"))
                        .header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks[?(@.id == '" + taskId + "')].deleted").value(true))
                .andExpect(jsonPath("$.lists[?(@.id == '" + listId + "')].deleted").value(true));
    }

    @Test
    void syncRequiresAuth() throws Exception {
        mockMvc.perform(get("/api/sync/changes?since=epoch"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/sync/push")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"lists\":[],\"tasks\":[],\"steps\":[]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void pushFillsCreatedByWithCurrentUser() throws Exception {
        String email = randomEmail();
        String auth = "Bearer " + registerAndLogin(email);
        Instant now = Instant.now();
        String listId = UUID.randomUUID().toString();
        String taskId = UUID.randomUUID().toString();

        push(auth, Map.of(
                "lists", List.of(listUpsert(listId, "审计清单", false, now)),
                "tasks", List.of(taskUpsert(taskId, listId, "审计任务", false, now)),
                "steps", List.of()));

        // push upsert 的新实体：createdBy/updatedBy = 当前登录用户 ID，而非 SYSTEM
        String userId = userRepository.findByEmail(email).orElseThrow().getId();
        TodoTask task = taskRepository.findByExternalId(taskId).orElseThrow();
        assertEquals(userId, task.getCreatedBy());
        assertEquals(userId, task.getUpdatedBy());
        assertFalse(task.getCreatedBy().equals(BaseEntity.SYSTEM));
    }

    @Test
    void purgedTaskCannotResurrectViaSync() throws Exception {        String token = registerAndLogin();
        String taskId = createTask(token, Map.of("title", "同步复活任务"));
        mockMvc.perform(delete("/api/tasks/" + taskId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/tasks/" + taskId + "/permanent").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        // 记录保留（软删除 + 清除标记），仅不再出现在回收站
        TodoTask purged = taskRepository.findByExternalId(taskId).orElseThrow();
        assertTrue(purged.getDeleted() && purged.getPurged());

        // 客户端带着更晚时间戳上报未删除版本 → 冲突，不复活
        String resp = push("Bearer " + token, Map.of(
                "lists", List.of(),
                "tasks", List.of(taskUpsert(taskId, null, "复活标题", false, Instant.now().plusSeconds(60))),
                "steps", List.of()));
        assertTrue(resp.contains("任务已彻底删除"), "应返回已清除冲突: " + resp);
        TodoTask after = taskRepository.findByExternalId(taskId).orElseThrow();
        assertTrue(after.getDeleted() && after.getPurged());
    }

    @Test
    void syncIncludesTagsAndTaskTagReferences() throws Exception {
        String auth = auth();
        Instant now = Instant.now();
        String tagId = UUID.randomUUID().toString();
        String taskId = UUID.randomUUID().toString();

        // 同批上报：标签 + 引用该标签的任务
        Map<String, Object> task = taskUpsert(taskId, null, "带标签任务", false, now);
        task.put("tagIds", List.of(tagId));
        push(auth, Map.of(
                "lists", List.of(),
                "tags", List.of(tagUpsert(tagId, "工作", false, now)),
                "tasks", List.of(task),
                "steps", List.of()));

        // 全量拉取：标签在顶层 tags[]，任务内联 tagIds
        mockMvc.perform(get("/api/sync/changes?since=epoch").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags[?(@.id == '" + tagId + "')].name").value("工作"))
                .andExpect(jsonPath("$.tasks[?(@.id == '" + taskId + "')].tagIds[0]").value(tagId));

        // 任务确实落库了标签引用
        assertTrue(taskRepository.findTagIdsByTaskId(taskRepository.findByExternalId(taskId).orElseThrow().getIdInternal()).contains(tagRepository.findByExternalId(tagId).orElseThrow().getIdInternal()));
    }

    @Test
    void taskReferencingUnknownTagIsRejected() throws Exception {
        String auth = auth();
        Instant now = Instant.now();
        String taskId = UUID.randomUUID().toString();
        String unknownTagId = UUID.randomUUID().toString();

        Map<String, Object> task = taskUpsert(taskId, null, "引用未同步标签", false, now);
        task.put("tagIds", List.of(unknownTagId));
        String resp = push(auth, Map.of(
                "lists", List.of(),
                "tags", List.of(),
                "tasks", List.of(task),
                "steps", List.of()));

        assertTrue(resp.contains("标签不存在或未同步"), "应返回标签未同步冲突: " + resp);
        assertTrue(taskRepository.findByExternalId(taskId).isEmpty(), "任务不应被创建");
    }

    @Test
    void tagDeletePropagatesAndTaskKeepsReference() throws Exception {
        String auth = auth();
        Instant now = Instant.now();
        String tagId = UUID.randomUUID().toString();
        String taskId = UUID.randomUUID().toString();

        Map<String, Object> task = taskUpsert(taskId, null, "带标签任务", false, now);
        task.put("tagIds", List.of(tagId));
        push(auth, Map.of(
                "lists", List.of(),
                "tags", List.of(tagUpsert(tagId, "临时标签", false, now)),
                "tasks", List.of(task),
                "steps", List.of()));

        // 删除标签
        push(auth, Map.of(
                "lists", List.of(),
                "tags", List.of(tagUpsert(tagId, "临时标签", true, now.plusSeconds(5))),
                "tasks", List.of(),
                "steps", List.of()));

        // 删除标记经同步传播；任务上的引用保留
        mockMvc.perform(get("/api/sync/changes?since=epoch").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags[?(@.id == '" + tagId + "')].deleted").value(true))
                .andExpect(jsonPath("$.tasks[?(@.id == '" + taskId + "')].tagIds[0]").value(tagId));
        assertTrue(taskRepository.findTagIdsByTaskId(taskRepository.findByExternalId(taskId).orElseThrow().getIdInternal()).contains(tagRepository.findByExternalId(tagId).orElseThrow().getIdInternal()));
    }

    @Test
    void tagLwwConflictKeepsServerVersion() throws Exception {
        String auth = auth();
        Instant now = Instant.now();
        String tagId = UUID.randomUUID().toString();

        push(auth, Map.of(
                "lists", List.of(),
                "tags", List.of(tagUpsert(tagId, "原始标签", false, now)),
                "tasks", List.of(),
                "steps", List.of()));

        // 过期时间戳的上报被拒绝
        String resp = push(auth, Map.of(
                "lists", List.of(),
                "tags", List.of(tagUpsert(tagId, "过期标签", false, now.minusSeconds(3600))),
                "tasks", List.of(),
                "steps", List.of()));
        assertTrue(resp.contains("\"tag\"") && resp.contains("\"" + tagId + "\""),
                "应返回 tag 冲突: " + resp);

        mockMvc.perform(get("/api/sync/changes?since=epoch").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags[?(@.id == '" + tagId + "')].name").value("原始标签"));

        // 更新时间戳的上报生效
        push(auth, Map.of(
                "lists", List.of(),
                "tags", List.of(tagUpsert(tagId, "最新标签", false, now.plusSeconds(60))),
                "tasks", List.of(),
                "steps", List.of()));
        mockMvc.perform(get("/api/sync/changes?since=epoch").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags[?(@.id == '" + tagId + "')].name").value("最新标签"));
    }
}
