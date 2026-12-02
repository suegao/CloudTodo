package com.cloudtodo;

import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.repository.TaskStepRepository;
import com.cloudtodo.repository.TodoTaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P0/P1 新功能集成测试：智能语法、回收站、分组、颜色图标、排序、建议、搜索过滤。
 */
@SpringBootTest
@AutoConfigureMockMvc
class P0P1FlowTest extends ApiTestBase {

    @Autowired
    private TodoTaskRepository taskRepository;
    @Autowired
    private TaskStepRepository stepRepository;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        token = registerAndLogin();
    }

    private String auth() {
        return "Bearer " + token;
    }

    /* ---------- P0-1 智能语法 ---------- */

    @Test
    void parseSmartEndpoint() throws Exception {
        mockMvc.perform(post("/api/tasks/parse-smart")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"明天下午3点开会 #工作 @项目排期 !\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("开会"))
                .andExpect(jsonPath("$.dueDate").value(LocalDate.now().plusDays(1).toString()))
                .andExpect(jsonPath("$.dueTime").value("15:00"))
                .andExpect(jsonPath("$.reminderAt").doesNotExist())
                .andExpect(jsonPath("$.important").value(true))
                .andExpect(jsonPath("$.listName").value("项目排期"))
                .andExpect(jsonPath("$.tagNames[0]").value("工作"));
    }

    @Test
    void parseSmartEndpointPlain() throws Exception {
        mockMvc.perform(post("/api/tasks/parse-smart")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"买牛奶\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("买牛奶"))
                .andExpect(jsonPath("$.dueDate").doesNotExist());
    }

    /* ---------- P0-4 回收站 ---------- */

    @Test
    void trashRestoreAndPermanentDelete() throws Exception {
        String taskId = createTask(token, Map.of("title", "待删除任务"));

        mockMvc.perform(delete("/api/tasks/" + taskId).header("Authorization", auth()))
                .andExpect(status().isOk());
        // 删除后详情 404，回收站可见
        mockMvc.perform(get("/api/tasks/" + taskId).header("Authorization", auth()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/tasks?view=trash").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").exists());

        // 恢复后重新可见
        mockMvc.perform(post("/api/tasks/" + taskId + "/restore").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(false));
        mockMvc.perform(get("/api/tasks/" + taskId).header("Authorization", auth()))
                .andExpect(status().isOk());

        // 再次删除并彻底删除
        mockMvc.perform(delete("/api/tasks/" + taskId).header("Authorization", auth()))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/tasks/" + taskId + "/permanent").header("Authorization", auth()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/tasks?view=trash").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").doesNotExist());
    }

    @Test
    void permanentDeleteKeepsRecordsMarkedPurged() throws Exception {
        String taskId = createTask(token, Map.of("title", "带步骤删除", "steps", java.util.List.of(Map.of("title", "步骤A"))));
        mockMvc.perform(delete("/api/tasks/" + taskId).header("Authorization", auth()))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/tasks/" + taskId + "/permanent").header("Authorization", auth()))
                .andExpect(status().isOk());
        // 恢复已不可能
        mockMvc.perform(post("/api/tasks/" + taskId + "/restore").header("Authorization", auth()))
                .andExpect(status().isNotFound());

        // 全局软删除约定：彻底清除后记录仍保留（deleted=true + purged=true），步骤记录同样保留
        TodoTask task = taskRepository.findByExternalId(taskId).orElseThrow();
        assertTrue(task.getDeleted() && task.getPurged(), "任务应标记为已软删除且已彻底清除");
        assertTrue(stepRepository.findByTaskId(taskRepository.findByExternalId(taskId).orElseThrow().getIdInternal()).stream()
                        .allMatch(s -> s.getDeleted() && !s.getTitle().isEmpty()),
                "步骤记录应保留且标记软删除");
    }

    /* ---------- P1-5/6 分组 + 颜色图标 ---------- */

    @Test
    void folderCrudAndListAssignment() throws Exception {
        // 建分组
        String folderId = objectMapper.readTree(mockMvc.perform(post("/api/folders")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"工作分组\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("id").asText();

        // 建清单并归入分组，带颜色和图标
        Map<String, Object> listBody = new LinkedHashMap<>();
        listBody.put("name", "工作清单");
        listBody.put("folderId", folderId);
        listBody.put("color", "#ff5500");
        listBody.put("icon", "💼");
        String listId = objectMapper.readTree(mockMvc.perform(post("/api/lists")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(listBody)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/lists").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + listId + "')].folderId").value(folderId))
                .andExpect(jsonPath("$[?(@.id == '" + listId + "')].color").value("#ff5500"))
                .andExpect(jsonPath("$[?(@.id == '" + listId + "')].icon").value("💼"));

        // 引用不存在的分组 → 404
        mockMvc.perform(post("/api/lists")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "坏清单", "folderId", "not-exist"))))
                .andExpect(status().isNotFound());

        // 重命名分组
        mockMvc.perform(put("/api/folders/" + folderId)
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"工作分组(改名)\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("工作分组(改名)"));

        // 删除分组 → 清单变为未分组（不删除清单）
        mockMvc.perform(delete("/api/folders/" + folderId).header("Authorization", auth()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/lists").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + listId + "')]").exists())
                .andExpect(jsonPath("$[?(@.id == '" + listId + "')].name").value("工作清单"));
        // 分组列表不再包含已删除分组
        mockMvc.perform(get("/api/folders").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + folderId + "')]").doesNotExist());
    }

    @Test
    void syncIncludesFolders() throws Exception {
        String folderId = UUID.randomUUID().toString();
        String listId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        String nowIso = now.toString();

        String resp = mockMvc.perform(post("/api/sync/push")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "folders", java.util.List.of(Map.of(
                                        "id", folderId, "name", "同步分组", "sortOrder", 1,
                                        "deleted", false, "updatedAt", nowIso)),
                                "lists", java.util.List.of(Map.of(
                                        "id", listId, "name", "同步清单", "deleted", false, "updatedAt", nowIso,
                                        "folderId", folderId, "color", "#123456", "icon", "📁")),
                                "tasks", java.util.List.of(),
                                "steps", java.util.List.of()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflicts").isEmpty())
                .andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertTrue(resp.contains("\"serverTime\""));

        mockMvc.perform(get("/api/sync/changes?since=epoch").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.folders[?(@.id == '" + folderId + "')]").exists())
                .andExpect(jsonPath("$.lists[?(@.id == '" + listId + "')].folderId").value(folderId))
                .andExpect(jsonPath("$.lists[?(@.id == '" + listId + "')].color").value("#123456"));
    }

    /* ---------- P1-7 排序 ---------- */

    @Test
    void sortOptions() throws Exception {
        createTask(token, Map.of("title", "香蕉任务", "dueDate", "2099-12-31"));
        createTask(token, Map.of("title", "苹果任务", "dueDate", "2026-01-01", "important", true));
        createTask(token, Map.of("title", "cherry任务"));

        // 按截止日期：苹果(2026) 在前，香蕉(2099) 其次，cherry(无)最后
        mockMvc.perform(get("/api/tasks?view=all&sort=due").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("苹果任务"))
                .andExpect(jsonPath("$[1].title").value("香蕉任务"))
                .andExpect(jsonPath("$[2].title").value("cherry任务"));

        // 按重要性：苹果(星标)在前
        mockMvc.perform(get("/api/tasks?view=all&sort=importance").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("苹果任务"));

        // 按字母：apple < banana < cherry
        mockMvc.perform(get("/api/tasks?view=all&sort=alpha").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("cherry任务")); // "cherry" < "香蕉"(中文 unicode 更大)
    }

    /* ---------- P1-9 建议 ---------- */

    @Test
    void suggestions() throws Exception {
        // 重要任务但未加入我的一天 → 应出现在建议中
        String importantTask = createTask(token, Map.of("title", "重要建议任务", "important", true));
        // 今天截止的任务 → 应出现在建议中
        String dueToday = createTask(token, Map.of("title", "今天截止任务", "dueDate", LocalDate.now().toString()));
        // 已加入我的一天 → 不应出现在建议中
        createTask(token, Map.of("title", "已加入任务", "important", true, "myDayDate", LocalDate.now().toString()));
        // 普通未来任务 → 不应出现
        createTask(token, Map.of("title", "普通任务", "dueDate", "2099-01-01"));

        mockMvc.perform(get("/api/tasks/suggestions").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + importantTask + "')]").exists())
                .andExpect(jsonPath("$[?(@.id == '" + dueToday + "')]").exists())
                .andExpect(jsonPath("$[?(@.title == '已加入任务')]").doesNotExist())
                .andExpect(jsonPath("$[?(@.title == '普通任务')]").doesNotExist());
    }

    /* ---------- P1-10 搜索 + 完成状态过滤 ---------- */

    @Test
    void searchWithCompletedFilter() throws Exception {
        createTask(token, Map.of("title", "搜索目标甲"));
        String doneId = createTask(token, Map.of("title", "搜索目标乙"));
        mockMvc.perform(post("/api/tasks/" + doneId + "/complete").header("Authorization", auth()))
                .andExpect(status().isOk());

        // q + completed=false → 只返回未完成的甲
        mockMvc.perform(get("/api/tasks?q=搜索&completed=false").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("搜索目标甲"));

        // q + completed=true → 只返回已完成的乙
        mockMvc.perform(get("/api/tasks?q=搜索&completed=true").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("搜索目标乙"));
    }
}
