package com.cloudtodo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 任务全流程测试：智能视图、我的一天、完成/重开、重复任务、步骤、删除、搜索、清单管理。
 */
@SpringBootTest
@AutoConfigureMockMvc
class TaskFlowTest extends ApiTestBase {

    private String token;
    private String listId;

    @BeforeEach
    void setUp() throws Exception {
        token = registerAndLogin();
        listId = createList(token, "工作");
    }

    @Test
    void createAndViewTask() throws Exception {
        String taskId = createTask(token, Map.of(
                "title", "写周报", "listId", listId, "dueDate", "2099-01-15", "important", true));

        mockMvc.perform(get("/api/tasks/" + taskId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("写周报"))
                .andExpect(jsonPath("$.important").value(true))
                .andExpect(jsonPath("$.listId").value(listId))
                .andExpect(jsonPath("$.listName").value("工作"));

        // 重要视图
        mockMvc.perform(get("/api/tasks?view=important").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").exists());
        // 已计划视图
        mockMvc.perform(get("/api/tasks?view=planned").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").exists());
        // 我的一天（截止日期在 2099，不应出现）
        mockMvc.perform(get("/api/tasks?view=myday").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").doesNotExist());
        // 清单任务
        mockMvc.perform(get("/api/lists/" + listId + "/tasks").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").exists());
    }

    @Test
    void dueTimeCrudAndCalendarView() throws Exception {
        String taskId = createTask(token, Map.of(
                "title", "带时间的任务", "dueDate", "2099-05-10", "dueTime", "09:00", "dueEndTime", "11:30"));

        // 创建回显（HH:mm 输出，秒省略）
        mockMvc.perform(get("/api/tasks/" + taskId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dueTime").value("09:00"))
                .andExpect(jsonPath("$.dueEndTime").value("11:30"));

        // 日历视图：区间内可见 / 区间外不可见 / 缺 from/to 报错
        mockMvc.perform(get("/api/tasks?view=calendar&from=2099-05-01&to=2099-05-31")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").exists());
        mockMvc.perform(get("/api/tasks?view=calendar&from=2099-06-01&to=2099-06-30")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").doesNotExist());
        mockMvc.perform(get("/api/tasks?view=calendar").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        // PUT 全量覆盖：不传时间字段即清除（non_null 序列化下字段不出现）
        mockMvc.perform(put("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("title", "带时间的任务", "dueDate", "2099-05-10"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dueTime").doesNotExist())
                .andExpect(jsonPath("$.dueEndTime").doesNotExist());
    }

    @Test
    void myDayFlow() throws Exception {
        String taskId = createTask(token, Map.of("title", "跑步 30 分钟", "dueDate", "2099-03-01"));
        mockMvc.perform(post("/api/tasks/" + taskId + "/my-day").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myDayDate").isNotEmpty());
        mockMvc.perform(get("/api/tasks?view=myday").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").exists());

        mockMvc.perform(delete("/api/tasks/" + taskId + "/my-day").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myDayDate").doesNotExist());
        mockMvc.perform(get("/api/tasks?view=myday").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").doesNotExist());
    }

    @Test
    void completeAndReopen() throws Exception {
        String taskId = createTask(token, Map.of("title", "买牛奶"));
        mockMvc.perform(post("/api/tasks/" + taskId + "/complete").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());
        mockMvc.perform(get("/api/tasks?view=completed").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").exists());
        mockMvc.perform(get("/api/tasks?view=all").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").doesNotExist());

        mockMvc.perform(post("/api/tasks/" + taskId + "/reopen").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(false));
    }

    @Test
    void recurringTaskSpawnsNextOccurrence() throws Exception {
        String today = LocalDate.now().toString();
        String tomorrow = LocalDate.now().plusDays(1).toString();
        String taskId = createTask(token, Map.of(
                "title", "每日站会", "dueDate", today, "repeatType", "DAILY", "repeatInterval", 1));

        mockMvc.perform(post("/api/tasks/" + taskId + "/complete").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));

        // 已计划视图中应出现下一次任务（截止日期为明天）
        mockMvc.perform(get("/api/tasks?view=planned").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.title == '每日站会' && @.dueDate == '" + tomorrow + "' && @.completed == false)]").exists());
    }

    @Test
    void stepsCrud() throws Exception {
        String taskId = createTask(token, Map.of("title", "旅行准备"));
        String stepId = objectMapper.readTree(mockMvc.perform(post("/api/tasks/" + taskId + "/steps")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("title", "订机票"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/steps/" + stepId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("title", "订机票", "completed", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));

        mockMvc.perform(get("/api/tasks/" + taskId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steps[0].title").value("订机票"))
                .andExpect(jsonPath("$.steps[0].completed").value(true));

        mockMvc.perform(delete("/api/steps/" + stepId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/tasks/" + taskId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steps").isEmpty());
    }

    @Test
    void updateTaskReplacesSteps() throws Exception {
        String taskId = createTask(token, Map.of("title", "购物清单",
                "steps", java.util.List.of(Map.of("title", "牛奶"), Map.of("title", "鸡蛋"))));
        mockMvc.perform(get("/api/tasks/" + taskId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steps.length()").value(2));

        // 全量替换：只保留“牛奶”并标记完成
        mockMvc.perform(put("/api/tasks/" + taskId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "购物清单",
                                "steps", java.util.List.of(Map.of("title", "牛奶", "completed", true))))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/tasks/" + taskId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steps.length()").value(1))
                .andExpect(jsonPath("$.steps[0].title").value("牛奶"))
                .andExpect(jsonPath("$.steps[0].completed").value(true));
    }

    @Test
    void deleteTaskAndClearCompleted() throws Exception {
        String taskId = createTask(token, Map.of("title", "临时任务"));
        mockMvc.perform(delete("/api/tasks/" + taskId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/tasks/" + taskId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        createTask(token, Map.of("title", "已完成任务A"));
        mockMvc.perform(post("/api/tasks/" + createTask(token, Map.of("title", "已完成任务B")) + "/complete")
                .header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mockMvc.perform(delete("/api/tasks/completed").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }

    @Test
    void searchByKeyword() throws Exception {
        createTask(token, Map.of("title", "买牛奶和面包"));
        createTask(token, Map.of("title", "写代码"));

        mockMvc.perform(get("/api/tasks?q=牛奶").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("买牛奶和面包"));
    }

    @Test
    void listRenameAndDelete() throws Exception {
        mockMvc.perform(put("/api/lists/" + listId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "工作-已改名"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("工作-已改名"));

        mockMvc.perform(get("/api/lists").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == '工作-已改名')]").exists());

        mockMvc.perform(delete("/api/lists/" + listId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/lists").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + listId + "')]").doesNotExist());
    }

    @Test
    void taskValidationError() throws Exception {
        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("title", ""))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void otherUsersTaskIsInvisible() throws Exception {
        String taskId = createTask(token, Map.of("title", "私密任务"));
        String otherToken = registerAndLogin();
        mockMvc.perform(get("/api/tasks/" + taskId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/tasks").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").doesNotExist());
    }
}
