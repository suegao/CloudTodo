package com.cloudtodo;

import com.cloudtodo.entity.Tag;
import com.cloudtodo.repository.TagRepository;
import com.cloudtodo.repository.TodoTaskRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 标签功能测试：CRUD、重名约束、任务挂标签/取消、按标签筛选、数据隔离、软删除。
 */
@SpringBootTest
@AutoConfigureMockMvc
class TagFlowTest extends ApiTestBase {

    @Autowired
    private TagRepository tagRepository;
    @Autowired
    private TodoTaskRepository taskRepository;

    /** 创建一个标签，返回标签 id */
    private String createTag(String token, String name) throws Exception {
        var result = mockMvc.perform(post("/api/tags")
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void tagCrud() throws Exception {
        String token = registerAndLogin();
        String auth = "Bearer " + token;

        // 创建
        String tagId = createTag(token, "工作");
        mockMvc.perform(get("/api/tags").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + tagId + "')].name").value("工作"));

        // 重命名
        mockMvc.perform(put("/api/tags/" + tagId).header("Authorization", auth)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "项目"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("项目"));

        // 删除（软删除）
        mockMvc.perform(delete("/api/tags/" + tagId).header("Authorization", auth))
                .andExpect(status().isOk());
        Tag tag = tagRepository.findByExternalId(tagId).orElseThrow();
        assertTrue(tag.getDeleted(), "标签应被软删除而非物理删除");
        // 已删除的标签不再出现在列表里
        mockMvc.perform(get("/api/tags").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + tagId + "')]").doesNotExist());
    }

    @Test
    void duplicateTagNameRejected() throws Exception {
        String token = registerAndLogin();
        createTag(token, "工作");
        // 同名再建返回 409
        mockMvc.perform(post("/api/tags")
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "工作"))))
                .andExpect(status().isConflict());
        // 改名撞上已有标签同样 409
        String other = createTag(token, "私事");
        mockMvc.perform(put("/api/tags/" + other).header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "工作"))))
                .andExpect(status().isConflict());
    }

    @Test
    void blankTagNameRejected() throws Exception {
        String token = registerAndLogin();
        mockMvc.perform(post("/api/tags")
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "  "))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void taskCarriesMultipleTags() throws Exception {
        String token = registerAndLogin();
        String auth = "Bearer " + token;
        String tagWork = createTag(token, "工作");
        String tagUrgent = createTag(token, "紧急");

        String taskId = createTask(token, Map.of(
                "title", "带标签的任务",
                "tagIds", List.of(tagWork, tagUrgent)));

        mockMvc.perform(get("/api/tasks/" + taskId).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tagIds").isArray())
                .andExpect(jsonPath("$.tagIds").value(org.hamcrest.Matchers.hasSize(2)));

        // 落库校验：两个标签都在
        List<Long> stored = taskRepository.findTagIdsByTaskId(taskRepository.findByExternalId(taskId).orElseThrow().getIdInternal());
        assertEquals(2, stored.size());
        assertTrue(stored.contains(tagRepository.findByExternalId(tagWork).orElseThrow().getIdInternal()));
        assertTrue(stored.contains(tagRepository.findByExternalId(tagUrgent).orElseThrow().getIdInternal()));

        // PUT 全量覆盖：只留一个标签
        mockMvc.perform(put("/api/tasks/" + taskId).header("Authorization", auth)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "带标签的任务",
                                "tagIds", List.of(tagUrgent)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tagIds").value(org.hamcrest.Matchers.hasSize(1)));

        // PUT 传空数组：清空所有标签
        mockMvc.perform(put("/api/tasks/" + taskId).header("Authorization", auth)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "带标签的任务",
                                "tagIds", List.of()))))
                .andExpect(status().isOk());
        assertTrue(taskRepository.findTagIdsByTaskId(taskRepository.findByExternalId(taskId).orElseThrow().getIdInternal()).isEmpty());
    }

    @Test
    void unknownTagRejectedOnTask() throws Exception {
        String token = registerAndLogin();
        // 引用不存在的标签返回 404
        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "引用不存在的标签",
                                "tagIds", List.of("no-such-tag-id")))))
                .andExpect(status().isNotFound());
    }

    @Test
    void filterTasksByTag() throws Exception {
        String token = registerAndLogin();
        String auth = "Bearer " + token;
        String tagWork = createTag(token, "工作");
        String tagPrivate = createTag(token, "私事");

        String workTask = createTask(token, Map.of("title", "工作任务", "tagIds", List.of(tagWork)));
        String privateTask = createTask(token, Map.of("title", "私事任务", "tagIds", List.of(tagPrivate)));
        createTask(token, Map.of("title", "无标签任务"));

        // 按标签筛选只返回该标签的任务
        mockMvc.perform(get("/api/tasks?tagId=" + tagWork).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(workTask))
                .andExpect(jsonPath("$[0].title").value("工作任务"));

        mockMvc.perform(get("/api/tasks?tagId=" + tagPrivate).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(privateTask));

        // 不传标签则返回全部
        mockMvc.perform(get("/api/tasks").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void tagsAreIsolatedBetweenUsers() throws Exception {
        String tokenA = registerAndLogin();
        String tokenB = registerAndLogin();
        String tagId = createTag(tokenA, "工作");

        // B 用户看不到 A 的标签
        mockMvc.perform(get("/api/tags").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + tagId + "')]").doesNotExist());

        // B 用户不能操作 A 的标签（404）
        mockMvc.perform(put("/api/tags/" + tagId).header("Authorization", "Bearer " + tokenB)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "偷改"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/tags/" + tagId).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // B 用户不能引用 A 的标签
        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "引用他人标签",
                                "tagIds", List.of(tagId)))))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingTagKeepsTaskReference() throws Exception {
        String token = registerAndLogin();
        String auth = "Bearer " + token;
        String tagId = createTag(token, "临时标签");
        String taskId = createTask(token, Map.of("title", "引用临时标签", "tagIds", List.of(tagId)));

        mockMvc.perform(delete("/api/tags/" + tagId).header("Authorization", auth))
                .andExpect(status().isOk());

        // 任务上的引用保留（软删除语义），标签本身已标记删除
        assertTrue(taskRepository.findTagIdsByTaskId(taskRepository.findByExternalId(taskId).orElseThrow().getIdInternal()).contains(tagRepository.findByExternalId(tagId).orElseThrow().getIdInternal()), "标签软删后任务引用应保留");
        assertTrue(tagRepository.findByExternalId(tagId).orElseThrow().getDeleted());
    }

    @Test
    void tagRequiresAuth() throws Exception {
        mockMvc.perform(get("/api/tags"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/tags")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "未登录"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void smartParseRecognizesTagAndListSyntax() throws Exception {
        String token = registerAndLogin();
        var result = mockMvc.perform(post("/api/tasks/parse-smart")
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("text", "开会 #工作 #紧急 @项目排期"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listName").value("项目排期"))
                .andExpect(jsonPath("$.tagNames").value(org.hamcrest.Matchers.contains("工作", "紧急")))
                .andExpect(jsonPath("$.title").value("开会"))
                .andReturn();
        assertFalse(result.getResponse().getContentAsString().contains("#"), "标题中不应残留 # 标记");
    }
}
