package com.cloudtodo;

import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.repository.TaskStepRepository;
import com.cloudtodo.repository.TodoListRepository;
import com.cloudtodo.repository.TodoTaskRepository;
import com.cloudtodo.repository.UserRepository;
import com.cloudtodo.service.PriorityBackfillRunner;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 免费版核心体验后端集成测试：优先级、自定义重复、同步完成、回收站、排序、批量、搜索和删除级联。
 * 重复与日历断言全部使用固定日期，避免测试受执行当天影响。
 */
@SpringBootTest
@AutoConfigureMockMvc
class TaskCoreFeaturesTest extends ApiTestBase {

    private static final LocalDate MONDAY = LocalDate.of(2026, 1, 5);
    private static final LocalDate FRIDAY = LocalDate.of(2026, 1, 9);

    @Autowired
    private TodoTaskRepository taskRepository;
    @Autowired
    private TodoListRepository listRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private TaskStepRepository stepRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PriorityBackfillRunner priorityBackfillRunner;

    private String token;
    private String userId;

    @BeforeEach
    void setUp() throws Exception {
        String email = randomEmail();
        token = registerAndLogin(email);
        userId = userRepository.findByEmail(email).orElseThrow().getId();
    }

    private String auth() {
        return "Bearer " + token;
    }

    private JsonNode read(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode createTaskJson(Map<String, Object> body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/tasks")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return read(result);
    }

    private JsonNode getTask(String id) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/tasks/" + id).header("Authorization", auth()))
                .andExpect(status().isOk())
                .andReturn();
        return read(result);
    }

    private JsonNode getTasks(String query) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/tasks?" + query).header("Authorization", auth()))
                .andExpect(status().isOk())
                .andReturn();
        return read(result);
    }

    private JsonNode push(Map<String, Object> body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/sync/push")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return read(result);
    }

    private JsonNode pull(String since) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/sync/changes").param("since", since)
                        .header("Authorization", auth()))
                .andExpect(status().isOk())
                .andReturn();
        return read(result);
    }

    private JsonNode findById(JsonNode array, String id) {
        for (JsonNode node : array) {
            if (id.equals(node.path("id").asText())) {
                return node;
            }
        }
        throw new AssertionError("未找到 id=" + id + "，实际响应=" + array);
    }

    private List<String> titles(JsonNode tasks) {
        List<String> result = new ArrayList<>();
        for (JsonNode task : tasks) {
            result.add(task.path("title").asText());
        }
        return result;
    }

    private JsonNode onlyPlannedTask(String title) throws Exception {
        JsonNode tasks = getTasks("view=planned&q=" + title);
        assertEquals(1, tasks.size(), tasks.toString());
        return tasks.get(0);
    }

    private Map<String, Object> taskUpsert(String id, String title, boolean completed, Instant updatedAt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", id);
        body.put("title", title);
        body.put("completed", completed);
        body.put("deleted", false);
        body.put("purged", false);
        body.put("updatedAt", updatedAt.toString());
        return body;
    }

    private Map<String, Object> folderUpsert(String id, String name, boolean deleted, Instant updatedAt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", id);
        body.put("name", name);
        body.put("deleted", deleted);
        body.put("updatedAt", updatedAt.toString());
        return body;
    }

    private Map<String, Object> listUpsert(String id, String name, String folderId, boolean deleted, Instant updatedAt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", id);
        body.put("name", name);
        body.put("folderId", folderId);
        body.put("deleted", deleted);
        body.put("updatedAt", updatedAt.toString());
        return body;
    }

    private Map<String, Object> tagUpsert(String id, String name, boolean deleted, Instant updatedAt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", id);
        body.put("name", name);
        body.put("deleted", deleted);
        body.put("updatedAt", updatedAt.toString());
        return body;
    }

    private String createTag(String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/tags")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String createFolder(String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/folders")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void priorityCompatibilityAndDerivedImportant() throws Exception {
        JsonNode none = createTaskJson(Map.of("title", "默认优先级"));
        assertEquals("NONE", none.path("priority").asText());
        assertFalse(none.path("important").asBoolean());
        assertEquals(1, none.path("repeatOccurrence").asInt());
        assertFalse(none.path("purged").asBoolean());

        JsonNode legacyImportant = createTaskJson(Map.of("title", "旧版重要", "important", true));
        assertEquals("HIGH", legacyImportant.path("priority").asText());
        assertTrue(legacyImportant.path("important").asBoolean());

        JsonNode explicitLow = createTaskJson(Map.of(
                "title", "显式低优先级", "priority", "LOW", "important", true));
        assertEquals("LOW", explicitLow.path("priority").asText());
        assertFalse(explicitLow.path("important").asBoolean());

        JsonNode explicitHigh = createTaskJson(Map.of(
                "title", "显式高优先级", "priority", "HIGH", "important", false));
        assertEquals("HIGH", explicitHigh.path("priority").asText());
        assertTrue(explicitHigh.path("important").asBoolean());

        mockMvc.perform(put("/api/tasks/" + explicitLow.path("id").asText())
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "更新为中等优先级", "priority", "MEDIUM", "important", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.important").value(false));
    }

    @Test
    void customWeekdaysShiftReminderAndCopySteps() throws Exception {
        String title = "自定义周一周三重复";
        JsonNode created = createTaskJson(Map.of(
                "title", title,
                "dueDate", MONDAY.toString(),
                "reminderAt", "2026-01-05T08:30",
                "repeatType", "WEEKLY",
                "repeatWeekdays", "3,1",
                "repeatCount", 3,
                "priority", "MEDIUM",
                "steps", List.of(Map.of("title", "准备材料"))));
        String taskId = created.path("id").asText();
        assertEquals("1,3", created.path("repeatWeekdays").asText());

        mockMvc.perform(post("/api/tasks/" + taskId + "/complete").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));

        JsonNode next = getTasks("view=planned&q=" + title).get(0);
        assertEquals(LocalDate.of(2026, 1, 7).toString(), next.path("dueDate").asText());
        assertEquals("2026-01-07T08:30:00", next.path("reminderAt").asText());
        assertEquals(2, next.path("repeatOccurrence").asInt());
        assertEquals("MEDIUM", next.path("priority").asText());
        assertEquals("1,3", next.path("repeatWeekdays").asText());
        assertEquals(1, next.path("steps").size());
        assertFalse(next.path("steps").get(0).path("completed").asBoolean());

        // 重复完成原任务不会重复生成下一次
        mockMvc.perform(post("/api/tasks/" + taskId + "/complete").header("Authorization", auth()))
                .andExpect(status().isOk());
        assertEquals(1, getTasks("view=planned&q=" + title).size());
    }

    @Test
    void weekdaysMonthlyYearlyAndLegacyFallbackRules() throws Exception {
        JsonNode weekdays = createTaskJson(Map.of(
                "title", "工作日重复", "dueDate", FRIDAY.toString(),
                "repeatType", "DAILY", "repeatWeekdays", "1,2,3,4,5"));
        mockMvc.perform(post("/api/tasks/" + weekdays.path("id").asText() + "/complete")
                        .header("Authorization", auth()))
                .andExpect(status().isOk());
        JsonNode weekdayNext = getTasks("view=planned&q=" + "工作日重复").get(0);
        assertEquals("2026-01-12", weekdayNext.path("dueDate").asText());

        JsonNode monthly = createTaskJson(Map.of(
                "title", "每月三十一日", "dueDate", "2026-01-31",
                "repeatType", "MONTHLY", "repeatDayOfMonth", 31));
        mockMvc.perform(post("/api/tasks/" + monthly.path("id").asText() + "/complete")
                        .header("Authorization", auth()))
                .andExpect(status().isOk());
        JsonNode monthlyNext = getTasks("view=planned&q=" + "每月三十一日").get(0);
        assertEquals("2026-02-28", monthlyNext.path("dueDate").asText());

        JsonNode yearly = createTaskJson(Map.of(
                "title", "闰日年度重复", "dueDate", "2024-02-29", "repeatType", "YEARLY"));
        mockMvc.perform(post("/api/tasks/" + yearly.path("id").asText() + "/complete")
                        .header("Authorization", auth()))
                .andExpect(status().isOk());
        JsonNode yearlyNext = getTasks("view=planned&q=" + "闰日年度重复").get(0);
        assertEquals("2025-02-28", yearlyNext.path("dueDate").asText());

        // 未提供新重复字段时回退旧 repeatType/repeatInterval
        JsonNode legacy = createTaskJson(Map.of(
                "title", "旧版每两天", "dueDate", MONDAY.toString(),
                "repeatType", "DAILY", "repeatInterval", 2));
        mockMvc.perform(post("/api/tasks/" + legacy.path("id").asText() + "/complete")
                        .header("Authorization", auth()))
                .andExpect(status().isOk());
        JsonNode legacyNext = getTasks("view=planned&q=" + "旧版每两天").get(0);
        assertEquals("2026-01-07", legacyNext.path("dueDate").asText());
    }

    @Test
    void repeatUntilAndRepeatCountStopAfterLastOccurrence() throws Exception {
        JsonNode until = createTaskJson(Map.of(
                "title", "截止日期限制重复", "dueDate", MONDAY.toString(),
                "repeatType", "DAILY", "repeatUntil", "2026-01-06"));
        String untilId = until.path("id").asText();
        mockMvc.perform(post("/api/tasks/" + untilId + "/complete").header("Authorization", auth()))
                .andExpect(status().isOk());
        JsonNode untilNext = getTasks("view=planned&q=" + "截止日期限制重复").get(0);
        assertEquals("2026-01-06", untilNext.path("dueDate").asText());
        mockMvc.perform(post("/api/tasks/" + untilNext.path("id").asText() + "/complete").header("Authorization", auth()))
                .andExpect(status().isOk());
        assertEquals(0, getTasks("view=planned&q=" + "截止日期限制重复").size());

        JsonNode counted = createTaskJson(Map.of(
                "title", "总次数限制重复", "dueDate", MONDAY.toString(),
                "repeatType", "DAILY", "repeatCount", 2));
        String countedId = counted.path("id").asText();
        mockMvc.perform(post("/api/tasks/" + countedId + "/complete").header("Authorization", auth()))
                .andExpect(status().isOk());
        JsonNode countedNext = getTasks("view=planned&q=" + "总次数限制重复").get(0);
        assertEquals(2, countedNext.path("repeatOccurrence").asInt());
        mockMvc.perform(post("/api/tasks/" + countedNext.path("id").asText() + "/complete").header("Authorization", auth()))
                .andExpect(status().isOk());
        assertEquals(0, getTasks("view=planned&q=" + "总次数限制重复").size());
    }

    @Test
    void putCompletionUsesSharedRepeatLogicOnlyOnce() throws Exception {
        String title = "PUT完成重复任务";
        JsonNode created = createTaskJson(Map.of(
                "title", title, "dueDate", MONDAY.toString(), "repeatType", "DAILY"));
        Map<String, Object> update = new LinkedHashMap<>();
        update.put("title", title);
        update.put("dueDate", MONDAY.toString());
        update.put("repeatType", "DAILY");
        update.put("completed", true);

        mockMvc.perform(put("/api/tasks/" + created.path("id").asText())
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));
        assertEquals(1, getTasks("view=planned&q=" + title).size());

        mockMvc.perform(put("/api/tasks/" + created.path("id").asText())
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk());
        assertEquals(1, getTasks("view=planned&q=" + title).size());
    }

    @Test
    void syncCompletionUsesSharedRepeatLogicAndMapsPriority() throws Exception {
        String taskId = UUID.randomUUID().toString();
        String title = "同步完成重复任务";
        Instant now = Instant.now();
        Map<String, Object> task = taskUpsert(taskId, title, false, now);
        task.put("dueDate", MONDAY.toString());
        task.put("repeatType", "WEEKLY");
        task.put("repeatWeekdays", "1,3");
        task.put("priority", "HIGH");
        task.put("important", false);
        JsonNode first = push(Map.of("tasks", List.of(task)));
        assertTrue(first.path("conflicts").isEmpty(), first.toString());

        JsonNode stored = getTask(taskId);
        assertEquals("HIGH", stored.path("priority").asText());
        assertTrue(stored.path("important").asBoolean());

        Map<String, Object> completed = taskUpsert(taskId, title, true, now.plusSeconds(60));
        completed.put("dueDate", MONDAY.toString());
        completed.put("repeatType", "WEEKLY");
        completed.put("repeatWeekdays", "1,3");
        completed.put("priority", "HIGH");
        JsonNode second = push(Map.of("tasks", List.of(completed)));
        assertTrue(second.path("conflicts").isEmpty(), second.toString());
        assertTrue(getTask(taskId).path("completed").asBoolean());

        JsonNode next = getTasks("view=planned&q=" + title).get(0);
        assertEquals("2026-01-07", next.path("dueDate").asText());
        assertEquals(2, next.path("repeatOccurrence").asInt());
        assertEquals("HIGH", next.path("priority").asText());
        JsonNode changesAfterPush = pull(second.path("serverTime").asText());
        assertEquals(next.path("id").asText(), findById(changesAfterPush.path("tasks"), next.path("id").asText()).path("id").asText());
    }

    @Test
    void syncRejectsMissingUpdatedAtAndDuplicateTagNames() throws Exception {
        String taskId = UUID.randomUUID().toString();
        Map<String, Object> task = taskUpsert(taskId, "缺少水位线", false, Instant.now());
        task.remove("updatedAt");
        JsonNode taskResult = push(Map.of("tasks", List.of(task)));
        assertEquals("updatedAt 不能为空", taskResult.path("conflicts").get(0).path("reason").asText());
        assertTrue(taskRepository.findByExternalId(taskId).isEmpty());

        String tag1 = UUID.randomUUID().toString();
        String tag2 = UUID.randomUUID().toString();
        Instant now = Instant.now();
        JsonNode tags = push(Map.of("tags", List.of(
                tagUpsert(tag1, "同步唯一标签", false, now),
                tagUpsert(tag2, "另一个标签", false, now))));
        assertTrue(tags.path("conflicts").isEmpty(), tags.toString());

        JsonNode duplicate = push(Map.of("tags", List.of(
                tagUpsert(tag2, "同步唯一标签", false, now.plusSeconds(60)))));
        assertEquals("标签已存在: 同步唯一标签", duplicate.path("conflicts").get(0).path("reason").asText());
        assertEquals("另一个标签", findById(pull("epoch").path("tags"), tag2).path("name").asText());
    }

    @Test
    void purgedIsReturnedBySyncAndHiddenFromTrash() throws Exception {
        JsonNode created = createTaskJson(Map.of("title", "彻底清除同步任务"));
        String taskId = created.path("id").asText();
        mockMvc.perform(delete("/api/tasks/" + taskId).header("Authorization", auth()))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/tasks/" + taskId + "/permanent").header("Authorization", auth()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/tasks?view=trash").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + taskId + "')]").doesNotExist());
        JsonNode purged = findById(pull("epoch").path("tasks"), taskId);
        assertTrue(purged.path("deleted").asBoolean());
        assertTrue(purged.path("purged").asBoolean());

        String syncTaskId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        push(Map.of("tasks", List.of(taskUpsert(syncTaskId, "同步彻底清除", false, now))));
        Map<String, Object> purge = taskUpsert(syncTaskId, "同步彻底清除", false, now.plusSeconds(60));
        purge.put("purged", true);
        JsonNode result = push(Map.of("tasks", List.of(purge)));
        assertTrue(result.path("conflicts").isEmpty(), result.toString());
        TodoTask stored = taskRepository.findByExternalId(syncTaskId).orElseThrow();
        assertTrue(stored.getDeleted());
        assertTrue(stored.getPurged());
        assertTrue(findById(pull("epoch").path("tasks"), syncTaskId).path("purged").asBoolean());
    }

    @Test
    void reorderUsesInputOrderAndFiltersUnknownOrForeignIds() throws Exception {
        String first = createTaskJson(Map.of("title", "排序一")).path("id").asText();
        String second = createTaskJson(Map.of("title", "排序二")).path("id").asText();
        String third = createTaskJson(Map.of("title", "排序三")).path("id").asText();
        String otherToken = registerAndLogin();
        String foreign = createTask(otherToken, Map.of("title", "他人任务"));

        mockMvc.perform(put("/api/tasks/reorder")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(
                                third, UUID.randomUUID().toString(), first, foreign, second, third))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(3));

        assertEquals(List.of("排序三", "排序一", "排序二"), titles(getTasks("view=all&sort=manual")));
        assertEquals(10.0, taskRepository.findByExternalId(third).orElseThrow().getSortOrder());
        assertEquals(20.0, taskRepository.findByExternalId(first).orElseThrow().getSortOrder());
        assertEquals(30.0, taskRepository.findByExternalId(second).orElseThrow().getSortOrder());
    }

    @Test
    void smartSortUsesCompletionMyDayPriorityDueDateAndCreatedTime() throws Exception {
        JsonNode done = createTaskJson(Map.of(
                "title", "智能排序已完成", "dueDate", "2020-01-01", "priority", "HIGH"));
        mockMvc.perform(post("/api/tasks/" + done.path("id").asText() + "/complete").header("Authorization", auth()))
                .andExpect(status().isOk());
        createTaskJson(Map.of("title", "智能排序未来高", "dueDate", "2099-01-01", "priority", "HIGH"));
        createTaskJson(Map.of("title", "智能排序逾期低", "dueDate", "2020-01-03", "priority", "LOW"));
        createTaskJson(Map.of("title", "智能排序逾期高晚", "dueDate", "2020-01-02", "priority", "HIGH"));
        createTaskJson(Map.of("title", "智能排序逾期高早", "dueDate", "2020-01-01", "priority", "HIGH"));
        createTaskJson(Map.of("title", "智能排序无截止中", "priority", "MEDIUM"));

        assertEquals(List.of(
                "智能排序逾期高早",
                "智能排序逾期高晚",
                "智能排序逾期低",
                "智能排序未来高",
                "智能排序无截止中"), titles(getTasks("view=all")));

        // 日历未传 completed 时包含已完成，smart 排序仍把已完成放最后
        assertEquals(List.of(
                "智能排序逾期高早",
                "智能排序逾期高晚",
                "智能排序逾期低",
                "智能排序未来高",
                "智能排序已完成"), titles(getTasks(
                "view=calendar&from=2020-01-01&to=2099-12-31&sort=smart")));
    }

    @Test
    void searchAndFiltersApplyToRegularAndCalendarViews() throws Exception {
        String listA = createList(token, "筛选清单A");
        String listB = createList(token, "筛选清单B");
        String tag = createTag("筛选标签");
        String otherTag = createTag("其他标签");
        String keyword = "备注关键字";

        JsonNode match = createTaskJson(Map.of(
                "title", "标题不含搜索词", "notes", keyword, "listId", listA,
                "tagIds", List.of(tag), "priority", "HIGH", "dueDate", "2026-01-10"));
        JsonNode completed = createTaskJson(Map.of(
                "title", "已完成备注关键字", "notes", keyword, "listId", listA,
                "tagIds", List.of(tag), "priority", "HIGH", "dueDate", "2026-01-11", "completed", true));
        createTaskJson(Map.of("title", "错误优先级", "notes", keyword, "listId", listA,
                "tagIds", List.of(tag), "priority", "LOW", "dueDate", "2026-01-12"));
        createTaskJson(Map.of("title", "错误清单", "notes", keyword, "listId", listB,
                "tagIds", List.of(tag), "priority", "HIGH", "dueDate", "2026-01-13"));
        createTaskJson(Map.of("title", "错误标签", "notes", keyword, "listId", listA,
                "tagIds", List.of(otherTag), "priority", "HIGH", "dueDate", "2026-01-14"));
        createTaskJson(Map.of("title", "错误日期", "notes", keyword, "listId", listA,
                "tagIds", List.of(tag), "priority", "HIGH", "dueDate", "2026-02-14"));

        assertEquals(6, getTasks("view=calendar&from=2026-01-01&to=2026-02-28&q=" + keyword).size());
        assertEquals(2, getTasks("view=calendar&from=2026-01-01&to=2026-01-31&q=" + keyword
                + "&listId=" + listA + "&tagId=" + tag + "&priority=HIGH").size());

        String filters = "q=" + keyword
                + "&listId=" + listA + "&tagId=" + tag + "&priority=HIGH"
                + "&from=2026-01-01&to=2026-01-31&completed=false";
        JsonNode regular = getTasks(filters);
        assertEquals(1, regular.size());
        assertEquals(match.path("id").asText(), regular.get(0).path("id").asText());

        JsonNode calendar = getTasks("view=calendar&" + filters);
        assertEquals(1, calendar.size());
        assertEquals(match.path("id").asText(), calendar.get(0).path("id").asText());

        JsonNode calendarCompleted = getTasks("view=calendar&" + filters.replace("completed=false", "completed=true"));
        assertEquals(1, calendarCompleted.size());
        assertEquals(completed.path("id").asText(), calendarCompleted.get(0).path("id").asText());
    }

    @Test
    void batchActionsAreUserIsolatedAndCompleteRepeatOnce() throws Exception {
        String listA = createList(token, "批量清单A");
        String listB = createList(token, "批量清单B");
        String tag = createTag("批量标签");
        JsonNode recurring = createTaskJson(Map.of(
                "title", "批量完成重复", "listId", listA, "dueDate", MONDAY.toString(), "repeatType", "DAILY"));
        JsonNode second = createTaskJson(Map.of("title", "批量第二个任务", "listId", listA));
        String otherToken = registerAndLogin();
        String foreign = createTask(otherToken, Map.of("title", "批量他人任务"));

        Map<String, Object> complete = new LinkedHashMap<>();
        complete.put("ids", List.of(recurring.path("id").asText(), foreign, UUID.randomUUID().toString()));
        complete.put("action", "COMPLETE");
        mockMvc.perform(post("/api/tasks/batch").header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(complete)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
        assertEquals(1, getTasks("view=planned&q=" + "批量完成重复").size());

        Map<String, Object> reopen = Map.of("ids", List.of(recurring.path("id").asText()), "action", "REOPEN");
        mockMvc.perform(post("/api/tasks/batch").header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reopen)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
        assertFalse(getTask(recurring.path("id").asText()).path("completed").asBoolean());

        List<String> ids = List.of(recurring.path("id").asText(), second.path("id").asText());
        Map<String, Object> move = Map.of("ids", ids, "action", "MOVE", "listId", listB);
        mockMvc.perform(post("/api/tasks/batch").header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(move)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2));
        assertEquals(listB, getTask(second.path("id").asText()).path("listId").asText());

        mockMvc.perform(post("/api/tasks/batch").header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", ids, "action", "ADD_TAG", "tagIds", List.of(tag)))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/tasks/batch").header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", ids, "action", "SET_PRIORITY", "priority", "HIGH"))))
                .andExpect(status().isOk());
        JsonNode prioritized = getTask(second.path("id").asText());
        assertEquals("HIGH", prioritized.path("priority").asText());
        assertTrue(prioritized.path("important").asBoolean());
        assertEquals(tag, prioritized.path("tagIds").get(0).asText());

        mockMvc.perform(post("/api/tasks/batch").header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", ids, "action", "REMOVE_TAG", "tagIds", List.of(tag)))))
                .andExpect(status().isOk());
        assertTrue(getTask(second.path("id").asText()).path("tagIds").isEmpty());

        mockMvc.perform(post("/api/tasks/batch").header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", List.of(second.path("id").asText(), foreign), "action", "DELETE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
        mockMvc.perform(get("/api/tasks/" + second.path("id").asText()).header("Authorization", auth()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/tasks/" + foreign).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk());
    }

    @Test
    void restDeleteCascadesClearReferencesAndSyncPullSeesChanges() throws Exception {
        String folderId = createFolder("REST删除分组");
        Map<String, Object> listBody = new LinkedHashMap<>();
        listBody.put("name", "REST删除清单");
        listBody.put("folderId", folderId);
        MvcResult listResult = mockMvc.perform(post("/api/lists").header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(listBody)))
                .andExpect(status().isOk()).andReturn();
        String listId = read(listResult).get("id").asText();
        String taskId = createTaskJson(Map.of("title", "REST删除级联任务", "listId", listId)).path("id").asText();
        String watermark = pull("epoch").path("serverTime").asText();

        mockMvc.perform(delete("/api/folders/" + folderId).header("Authorization", auth()))
                .andExpect(status().isOk());
        assertNull(listRepository.findByExternalId(listId).orElseThrow().getFolder());

        mockMvc.perform(delete("/api/lists/" + listId).header("Authorization", auth()))
                .andExpect(status().isOk());
        assertNull(taskRepository.findByExternalId(taskId).orElseThrow().getList());

        JsonNode changes = pull(watermark);
        assertTrue(findById(changes.path("lists"), listId).path("folderId").isNull());
        assertTrue(findById(changes.path("tasks"), taskId).path("listId").isNull());
    }

    @Test
    void syncDeleteCascadesClearFolderAndListReferences() throws Exception {
        String folderId = UUID.randomUUID().toString();
        String listId = UUID.randomUUID().toString();
        String taskId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Map<String, Object> task = taskUpsert(taskId, "同步删除级联任务", false, now);
        task.put("listId", listId);
        JsonNode first = push(Map.of(
                "folders", List.of(folderUpsert(folderId, "同步删除分组", false, now)),
                "lists", List.of(listUpsert(listId, "同步删除清单", folderId, false, now)),
                "tasks", List.of(task)));
        assertTrue(first.path("conflicts").isEmpty(), first.toString());
        String watermark = pull("epoch").path("serverTime").asText();

        JsonNode folderDelete = push(Map.of("folders", List.of(
                folderUpsert(folderId, "同步删除分组", true, now.plusSeconds(60)))));
        assertTrue(folderDelete.path("conflicts").isEmpty(), folderDelete.toString());
        JsonNode afterFolder = pull(watermark);
        assertTrue(findById(afterFolder.path("lists"), listId).path("folderId").isNull());

        String secondWatermark = afterFolder.path("serverTime").asText();
        JsonNode listDelete = push(Map.of("lists", List.of(
                listUpsert(listId, "同步删除清单", null, true, now.plusSeconds(120)))));
        assertTrue(listDelete.path("conflicts").isEmpty(), listDelete.toString());
        JsonNode afterList = pull(secondWatermark);
        assertTrue(findById(afterList.path("tasks"), taskId).path("listId").isNull());
    }

    @Test
    void syncNewCompletedRepeatGeneratesNextAndPushWatermarkIncludesIt() throws Exception {
        String taskId = UUID.randomUUID().toString();
        String title = "同步新建即完成重复";
        Map<String, Object> task = taskUpsert(taskId, title, true, Instant.now());
        task.put("dueDate", MONDAY.toString());
        task.put("repeatType", "DAILY");

        JsonNode response = push(Map.of("tasks", List.of(task)));
        assertTrue(response.path("conflicts").isEmpty(), response.toString());
        assertTrue(getTask(taskId).path("completed").asBoolean());

        JsonNode next = onlyPlannedTask(title);
        assertEquals("2026-01-06", next.path("dueDate").asText());
        assertEquals(2, next.path("repeatOccurrence").asInt());
        assertEquals(taskRepository.findByExternalId(taskId).orElseThrow().getIdInternal(), taskRepository.findByExternalId(next.path("id").asText()).orElseThrow().getRepeatSourceId());

        // push 响应水位线必须早于本次生成下一次任务，随后 pull 不能跳过新 occurrence。
        JsonNode changes = pull(response.path("serverTime").asText());
        assertEquals(next.path("id").asText(), findById(changes.path("tasks"), next.path("id").asText()).path("id").asText());
    }

    @Test
    void restCreateCompletedRepeatAlsoGeneratesOnlyNext() throws Exception {
        String title = "REST新建即完成重复";
        JsonNode created = createTaskJson(Map.of(
                "title", title, "dueDate", MONDAY.toString(), "repeatType", "DAILY", "completed", true));
        assertTrue(created.path("completed").asBoolean());
        JsonNode next = onlyPlannedTask(title);
        assertEquals("2026-01-06", next.path("dueDate").asText());
        assertEquals(2, next.path("repeatOccurrence").asInt());
    }

    @Test
    void completeReopenCompleteDoesNotGenerateDuplicateOccurrence() throws Exception {
        String title = "完成重开再完成";
        String sourceId = createTaskJson(Map.of(
                "title", title, "dueDate", MONDAY.toString(), "repeatType", "DAILY")).path("id").asText();

        mockMvc.perform(post("/api/tasks/" + sourceId + "/complete").header("Authorization", auth()))
                .andExpect(status().isOk());
        String firstNextId = onlyPlannedTask(title).path("id").asText();
        assertEquals(1, taskRepository.findByRepeatSourceId(taskRepository.findByExternalId(sourceId).orElseThrow().getIdInternal()).size());

        mockMvc.perform(post("/api/tasks/" + sourceId + "/reopen").header("Authorization", auth()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/tasks/" + sourceId + "/complete").header("Authorization", auth()))
                .andExpect(status().isOk());

        assertEquals(1, taskRepository.findByRepeatSourceId(taskRepository.findByExternalId(sourceId).orElseThrow().getIdInternal()).size());
        assertEquals(firstNextId, taskRepository.findByRepeatSourceId(taskRepository.findByExternalId(sourceId).orElseThrow().getIdInternal()).get(0).getId());
    }

    @Test
    void concurrentRestAndSyncCompleteGenerateOnlyOneOccurrence() throws Exception {
        String title = "并发完成重复";
        String sourceId = createTaskJson(Map.of(
                "title", title, "dueDate", MONDAY.toString(), "repeatType", "DAILY")).path("id").asText();
        Map<String, Object> syncComplete = taskUpsert(sourceId, title, true, Instant.now().plusSeconds(60));
        syncComplete.put("dueDate", MONDAY.toString());
        syncComplete.put("repeatType", "DAILY");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Void> rest = executor.submit(() -> {
                ready.countDown();
                start.await();
                mockMvc.perform(post("/api/tasks/" + sourceId + "/complete").header("Authorization", auth()))
                        .andExpect(status().isOk());
                return null;
            });
            Future<Void> sync = executor.submit(() -> {
                ready.countDown();
                start.await();
                JsonNode response = push(Map.of("tasks", List.of(syncComplete)));
                assertTrue(response.path("conflicts").isEmpty(), response.toString());
                return null;
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            rest.get(15, TimeUnit.SECONDS);
            sync.get(15, TimeUnit.SECONDS);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }

        assertEquals(1, taskRepository.findByRepeatSourceId(taskRepository.findByExternalId(sourceId).orElseThrow().getIdInternal()).size());
    }

    @Test
    void weekdaysAliasMapsToDailyWeekdaysForRestAndSync() throws Exception {
        JsonNode rest = createTaskJson(Map.of(
                "title", "REST工作日别名", "dueDate", FRIDAY.toString(), "repeatType", "WEEKDAYS"));
        assertEquals("DAILY", rest.path("repeatType").asText());
        assertEquals("1,2,3,4,5", rest.path("repeatWeekdays").asText());
        mockMvc.perform(post("/api/tasks/" + rest.path("id").asText() + "/complete").header("Authorization", auth()))
                .andExpect(status().isOk());
        assertEquals("2026-01-12", onlyPlannedTask("REST工作日别名").path("dueDate").asText());

        String syncId = UUID.randomUUID().toString();
        Map<String, Object> sync = taskUpsert(syncId, "同步工作日别名", true, Instant.now());
        sync.put("dueDate", FRIDAY.toString());
        sync.put("repeatType", "WEEKDAYS");
        JsonNode response = push(Map.of("tasks", List.of(sync)));
        assertTrue(response.path("conflicts").isEmpty(), response.toString());
        JsonNode stored = getTask(syncId);
        assertEquals("DAILY", stored.path("repeatType").asText());
        assertEquals("1,2,3,4,5", stored.path("repeatWeekdays").asText());
        assertEquals("2026-01-12", onlyPlannedTask("同步工作日别名").path("dueDate").asText());
    }

    @Test
    void syncMissingRepeatOccurrencePreservesExistingValue() throws Exception {
        String taskId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Map<String, Object> created = taskUpsert(taskId, "保留出现序号", false, now);
        created.put("dueDate", MONDAY.toString());
        created.put("repeatType", "DAILY");
        created.put("repeatOccurrence", 3);
        assertTrue(push(Map.of("tasks", List.of(created))).path("conflicts").isEmpty());

        Map<String, Object> legacyUpdate = taskUpsert(taskId, "保留出现序号", false, now.plusSeconds(60));
        legacyUpdate.put("dueDate", MONDAY.toString());
        legacyUpdate.put("repeatType", "DAILY");
        JsonNode response = push(Map.of("tasks", List.of(legacyUpdate)));
        assertTrue(response.path("conflicts").isEmpty(), response.toString());
        assertEquals(3, getTask(taskId).path("repeatOccurrence").asInt());
    }

    @Test
    void monthlyAndYearlyRepeatsKeepAnchorDayWithoutDrift() throws Exception {
        JsonNode monthly = createTaskJson(Map.of(
                "title", "月末锚点重复", "dueDate", "2026-01-31", "repeatType", "MONTHLY"));
        for (String expected : List.of("2026-02-28", "2026-03-31", "2026-04-30")) {
            mockMvc.perform(post("/api/tasks/" + monthly.path("id").asText() + "/complete").header("Authorization", auth()))
                    .andExpect(status().isOk());
            monthly = onlyPlannedTask("月末锚点重复");
            assertEquals(expected, monthly.path("dueDate").asText());
            assertEquals(31, monthly.path("repeatDayOfMonth").asInt());
        }

        JsonNode yearly = createTaskJson(Map.of(
                "title", "闰日锚点重复", "dueDate", "2024-02-29", "repeatType", "YEARLY"));
        for (String expected : List.of("2025-02-28", "2026-02-28", "2027-02-28", "2028-02-29")) {
            mockMvc.perform(post("/api/tasks/" + yearly.path("id").asText() + "/complete").header("Authorization", auth()))
                    .andExpect(status().isOk());
            yearly = onlyPlannedTask("闰日锚点重复");
            assertEquals(expected, yearly.path("dueDate").asText());
            assertEquals(29, yearly.path("repeatDayOfMonth").asInt());
        }
    }

    @Test
    void purgedTaskRejectsChildReactivationAndSyncStepsExposeDeleted() throws Exception {
        JsonNode created = createTaskJson(Map.of("title", "彻底清除保护任务"));
        String taskId = created.path("id").asText();
        String stepId = read(mockMvc.perform(post("/api/tasks/" + taskId + "/steps")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"原始步骤\"}"))
                .andExpect(status().isOk()).andReturn()).path("id").asText();
        String attachmentId = read(mockMvc.perform(multipart("/api/tasks/" + taskId + "/attachments")
                        .file(new MockMultipartFile("file", "purge.txt", "text/plain", "data".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", auth()))
                .andExpect(status().isOk()).andReturn()).path("id").asText();

        mockMvc.perform(delete("/api/tasks/" + taskId).header("Authorization", auth()))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/tasks/" + taskId + "/permanent").header("Authorization", auth()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/tasks/" + taskId + "/steps").header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"不能新增\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/steps/" + stepId).header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"不能更新\",\"completed\":true}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(multipart("/api/tasks/" + taskId + "/attachments")
                        .file(new MockMultipartFile("file", "new.txt", "text/plain", "x".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", auth()))
                .andExpect(status().isNotFound());

        Map<String, Object> reactivateStep = new LinkedHashMap<>();
        reactivateStep.put("id", stepId);
        reactivateStep.put("taskId", taskId);
        reactivateStep.put("title", "不能激活");
        reactivateStep.put("completed", false);
        reactivateStep.put("deleted", false);
        reactivateStep.put("updatedAt", Instant.now().plusSeconds(60).toString());
        JsonNode conflict = push(Map.of("steps", List.of(reactivateStep)));
        assertEquals("任务已彻底删除，不能激活步骤", conflict.path("conflicts").get(0).path("reason").asText());
        assertTrue(stepRepository.findByExternalId(stepId).orElseThrow().getDeleted());

        JsonNode changes = pull("epoch");
        assertTrue(findById(changes.path("steps"), stepId).path("deleted").asBoolean());
        assertTrue(findById(changes.path("attachments"), attachmentId).path("deleted").asBoolean());
        JsonNode purgedTask = findById(changes.path("tasks"), taskId);
        assertTrue(purgedTask.path("purged").asBoolean());
        assertTrue(purgedTask.path("steps").get(0).path("deleted").asBoolean());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void syncDeletedTaskKeepsActiveListAndClearsMissingList() throws Exception {
        String listId = createList(token, "删除墓碑保留清单");
        String taskId = createTaskJson(Map.of("title", "删除墓碑任务", "listId", listId)).path("id").asText();
        Instant now = Instant.now();

        Map<String, Object> deleted = taskUpsert(taskId, "删除墓碑任务", false, now.plusSeconds(60));
        deleted.put("deleted", true);
        deleted.put("listId", null);
        JsonNode first = push(Map.of("tasks", List.of(deleted)));
        assertTrue(first.path("conflicts").isEmpty(), first.toString());
        assertEquals(listId, taskRepository.findByExternalId(taskId).orElseThrow().getList().getId());

        Map<String, Object> missingList = taskUpsert(taskId, "删除墓碑任务", false, now.plusSeconds(120));
        missingList.put("deleted", true);
        missingList.put("listId", UUID.randomUUID().toString());
        JsonNode second = push(Map.of("tasks", List.of(missingList)));
        assertTrue(second.path("conflicts").isEmpty(), second.toString());
        assertNull(taskRepository.findByExternalId(taskId).orElseThrow().getList());
    }

    @Test
    void searchTreatsLikeWildcardsAsLiteralCharacters() throws Exception {
        createTaskJson(Map.of("title", "100% 完成"));
        createTaskJson(Map.of("title", "100X 完成"));
        createTaskJson(Map.of("title", "a_b"));
        createTaskJson(Map.of("title", "axb"));
        createTaskJson(Map.of("title", "a!b"));

        mockMvc.perform(get("/api/tasks").param("q", "%").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("100% 完成"));
        mockMvc.perform(get("/api/tasks").param("q", "_").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("a_b"));
        mockMvc.perform(get("/api/tasks").param("q", "!").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("a!b"));
    }

    @Test
    void priorityBackfillIsRepeatableAndKeepsExplicitPriority() throws Exception {
        String legacyId = createTaskJson(Map.of("title", "旧重要数据")).path("id").asText();
        String explicitId = createTaskJson(Map.of("title", "显式低优先级", "priority", "LOW")).path("id").asText();
        jdbcTemplate.update("update todo_tasks set important = true, priority = 'NONE' where external_id = ?", legacyId);

        priorityBackfillRunner.run(new DefaultApplicationArguments());
        assertEquals("HIGH", jdbcTemplate.queryForObject(
                "select priority from todo_tasks where external_id = ?", String.class, legacyId));
        assertEquals("LOW", jdbcTemplate.queryForObject(
                "select priority from todo_tasks where external_id = ?", String.class, explicitId));

        priorityBackfillRunner.run(new DefaultApplicationArguments());
        assertEquals("HIGH", jdbcTemplate.queryForObject(
                "select priority from todo_tasks where external_id = ?", String.class, legacyId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from todo_tasks where external_id = ? and important = true and (priority is null or priority = 'NONE')",
                Integer.class, legacyId));
    }

    @Test
    void listColorValidationRejectsUnsafeRestAndSyncValues() throws Exception {
        mockMvc.perform(post("/api/lists").header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"危险颜色\",\"color\":\"red; background:url(javascript:alert(1))\"}"))
                .andExpect(status().isBadRequest());

        String validId = read(mockMvc.perform(post("/api/lists").header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"合法颜色\",\"color\":\"#abc\"}"))
                .andExpect(status().isOk()).andReturn()).path("id").asText();
        assertEquals("#abc", listRepository.findByExternalId(validId).orElseThrow().getColor());

        String invalidId = UUID.randomUUID().toString();
        Map<String, Object> invalid = listUpsert(invalidId, "同步危险颜色", null, false, Instant.now());
        invalid.put("color", "#12345");
        JsonNode invalidResponse = push(Map.of("lists", List.of(invalid)));
        assertEquals("清单颜色格式不正确，仅允许 #RGB 或 #RRGGBB",
                invalidResponse.path("conflicts").get(0).path("reason").asText());
        assertTrue(listRepository.findByExternalId(invalidId).isEmpty());

        Map<String, Object> update = listUpsert(validId, "合法颜色", null, false, Instant.now().plusSeconds(60));
        update.put("color", "url(x)");
        JsonNode updateResponse = push(Map.of("lists", List.of(update)));
        assertTrue(updateResponse.path("conflicts").get(0).path("reason").asText().contains("颜色格式不正确"));
        assertEquals("#abc", listRepository.findByExternalId(validId).orElseThrow().getColor());
    }
}
