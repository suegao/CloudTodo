package com.cloudtodo;

import com.cloudtodo.entity.Habit;
import com.cloudtodo.repository.HabitRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 习惯、打卡、专注记录与同步集成测试。 */
@SpringBootTest
@AutoConfigureMockMvc
class FocusHabitFlowTest extends ApiTestBase {

    @Autowired
    private HabitRepository habitRepository;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        token = registerAndLogin();
    }

    private String auth() {
        return "Bearer " + token;
    }

    private String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    @Test
    void habitCrudArchiveAndIdempotentCheckin() throws Exception {
        String habitId = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/habits")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "id", habitId,
                                "name", "阅读 20 分钟",
                                "icon", "📚",
                                "color", "#3b6fd4"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(habitId))
                .andExpect(jsonPath("$.archived").value(false));

        mockMvc.perform(get("/api/habits").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + habitId + "')].name").value("阅读 20 分钟"));

        LocalDate today = LocalDate.of(2026, 12, 2);
        Map<String, Object> checkin = new LinkedHashMap<>();
        checkin.put("id", UUID.randomUUID().toString());
        checkin.put("completed", true);
        mockMvc.perform(put("/api/habits/" + habitId + "/checkins/" + today)
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(checkin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.checkinDate").value(today.toString()));

        // 同一日期重复设置保持一条记录
        mockMvc.perform(put("/api/habits/" + habitId + "/checkins/" + today)
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(checkin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));
        mockMvc.perform(get("/api/habits/" + habitId + "/checkins").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        checkin.put("completed", false);
        mockMvc.perform(put("/api/habits/" + habitId + "/checkins/" + today)
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(checkin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(false));

        mockMvc.perform(put("/api/habits/" + habitId)
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "name", "阅读 20 分钟",
                                "icon", "📚",
                                "color", "#3b6fd4",
                                "archived", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true));

        checkin.put("completed", true);
        mockMvc.perform(put("/api/habits/" + habitId + "/checkins/" + today)
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(checkin)))
                .andExpect(status().isConflict());
    }

    @Test
    void focusSessionCreateQueryAndValidation() throws Exception {
        String taskId = createTask(token, Map.of("title", "专注任务"));
        Instant endedAt = Instant.now();
        Instant startedAt = endedAt.minus(25, ChronoUnit.MINUTES);
        String sessionId = UUID.randomUUID().toString();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", sessionId);
        body.put("taskId", taskId);
        body.put("focusDate", LocalDate.of(2026, 12, 2).toString());
        body.put("startedAt", startedAt.toString());
        body.put("endedAt", endedAt.toString());
        body.put("plannedDurationSeconds", 1500);
        body.put("actualDurationSeconds", 1500);
        body.put("status", "COMPLETED");

        mockMvc.perform(post("/api/focus/sessions")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sessionId))
                .andExpect(jsonPath("$.taskTitle").value("专注任务"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(get("/api/focus/sessions")
                        .param("from", LocalDate.of(2026, 12, 2).toString())
                        .param("to", LocalDate.of(2026, 12, 2).toString())
                        .param("taskId", taskId)
                        .header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + sessionId + "')].actualDurationSeconds").value(1500));

        body.put("plannedDurationSeconds", 10);
        mockMvc.perform(post("/api/focus/sessions")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void habitIsIsolatedBetweenUsers() throws Exception {
        String habitId = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/habits")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("id", habitId, "name", "私密习惯"))))
                .andExpect(status().isOk());

        String otherToken = registerAndLogin();
        mockMvc.perform(get("/api/habits/" + habitId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        assertTrue(habitRepository.findByExternalId(habitId).isPresent());
    }

    @Test
    void syncPushAndPullIncludeHabitsCheckinsAndFocusSessions() throws Exception {
        Instant now = Instant.now();
        String habitId = UUID.randomUUID().toString();
        String checkinId = UUID.randomUUID().toString();
        String sessionId = UUID.randomUUID().toString();
        LocalDate today = LocalDate.of(2026, 12, 2);

        Map<String, Object> habit = new LinkedHashMap<>();
        habit.put("id", habitId);
        habit.put("name", "同步习惯");
        habit.put("icon", "🌱");
        habit.put("color", "#107c10");
        habit.put("archived", false);
        habit.put("deleted", false);
        habit.put("updatedAt", now.toString());

        Map<String, Object> checkin = new LinkedHashMap<>();
        checkin.put("id", checkinId);
        checkin.put("habitId", habitId);
        checkin.put("checkinDate", today.toString());
        checkin.put("completed", true);
        checkin.put("checkedAt", now.toString());
        checkin.put("deleted", false);
        checkin.put("updatedAt", now.toString());

        Map<String, Object> session = new LinkedHashMap<>();
        session.put("id", sessionId);
        session.put("taskId", null);
        session.put("focusDate", today.toString());
        session.put("startedAt", now.minus(25, ChronoUnit.MINUTES).toString());
        session.put("endedAt", now.toString());
        session.put("plannedDurationSeconds", 1500);
        session.put("actualDurationSeconds", 1500);
        session.put("status", "COMPLETED");
        session.put("deleted", false);
        session.put("updatedAt", now.toString());

        mockMvc.perform(post("/api/sync/push")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "habits", List.of(habit),
                                "habitCheckins", List.of(checkin),
                                "focusSessions", List.of(session)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflicts").isEmpty());

        mockMvc.perform(get("/api/sync/changes?since=epoch").header("Authorization", auth()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.habits[?(@.id == '" + habitId + "')].name").value("同步习惯"))
                .andExpect(jsonPath("$.habitCheckins[?(@.id == '" + checkinId + "')].completed").value(true))
                .andExpect(jsonPath("$.focusSessions[?(@.id == '" + sessionId + "')].taskTitle").value("自由专注"));
    }

    /** 客户端不传 id 时必须落到与 Android/Web 相同的确定性 UUID，否则同一天会重复打卡。 */
    @Test
    void checkinWithoutIdFallsBackToDeterministicUuid() throws Exception {
        String habitId = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/habits")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("id", habitId, "name", "确定性 id 习惯"))))
                .andExpect(status().isOk());

        LocalDate day = LocalDate.of(2026, 12, 2);
        String expected = UUID.nameUUIDFromBytes(
                ("habit:" + habitId + ":" + day).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        mockMvc.perform(put("/api/habits/" + habitId + "/checkins/" + day)
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("completed", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(expected));
    }

    /** 超长字段必须走 conflicts，而不是让整批 push 因数据库列长度报 500（否则客户端 dirty 队列永远清不掉）。 */
    @Test
    void syncPushRejectsOversizedHabitNameAndIcon() throws Exception {
        Instant now = Instant.now();
        String longNameId = UUID.randomUUID().toString();
        Map<String, Object> longName = new LinkedHashMap<>();
        longName.put("id", longNameId);
        longName.put("name", "长".repeat(200));
        longName.put("archived", false);
        longName.put("deleted", false);
        longName.put("updatedAt", now.toString());

        String longIconId = UUID.randomUUID().toString();
        Map<String, Object> longIcon = new LinkedHashMap<>();
        longIcon.put("id", longIconId);
        longIcon.put("name", "图标过长");
        longIcon.put("icon", "🌱".repeat(20));
        longIcon.put("archived", false);
        longIcon.put("deleted", false);
        longIcon.put("updatedAt", now.toString());

        mockMvc.perform(post("/api/sync/push")
                        .header("Authorization", auth())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("habits", List.of(longName, longIcon)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflicts.length()").value(2))
                .andExpect(jsonPath("$.conflicts[?(@.id == '" + longNameId + "')].reason")
                        .value("习惯名称最长 128 字符"))
                .andExpect(jsonPath("$.conflicts[?(@.id == '" + longIconId + "')].reason")
                        .value("习惯图标最长 32 字符"));
    }
}
