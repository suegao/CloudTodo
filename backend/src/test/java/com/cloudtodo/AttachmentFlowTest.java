package com.cloudtodo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 附件上传/下载/删除测试（本地存储模式）。
 */
@SpringBootTest
@AutoConfigureMockMvc
class AttachmentFlowTest extends ApiTestBase {

    private String token;
    private String taskId;

    @BeforeEach
    void setUp() throws Exception {
        token = registerAndLogin();
        String listId = createList(token, "附件清单");
        taskId = createTask(token, Map.of("title", "带附件的任务", "listId", listId));
    }

    private String upload(MockMultipartFile file, String auth) throws Exception {
        return objectMapper.readTree(mockMvc.perform(multipart("/api/tasks/" + taskId + "/attachments")
                        .file(file)
                        .header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storageType").value("LOCAL"))
                .andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void uploadDownloadDelete() throws Exception {
        byte[] content = "Hello CloudTodo 附件".getBytes(StandardCharsets.UTF_8);
        String attId = upload(new MockMultipartFile("file", "你好.txt", "text/plain", content),
                "Bearer " + token);

        mockMvc.perform(get("/api/tasks/" + taskId + "/attachments").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("你好.txt"))
                .andExpect(jsonPath("$[0].size").value(content.length));

        mockMvc.perform(get("/api/attachments/" + attId + "/download").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .bytes(content));

        mockMvc.perform(delete("/api/attachments/" + attId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/tasks/" + taskId + "/attachments").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get("/api/attachments/" + attId + "/download").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void uploadEmptyFileRejected() throws Exception {
        mockMvc.perform(multipart("/api/tasks/" + taskId + "/attachments")
                        .file(new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void storageInfoIsLocal() throws Exception {
        mockMvc.perform(get("/api/system/storage-info").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storageType").value("LOCAL"));
    }

    @Test
    void otherUsersCannotAccessAttachment() throws Exception {
        byte[] content = "secret".getBytes(StandardCharsets.UTF_8);
        String attId = upload(new MockMultipartFile("file", "secret.txt", "text/plain", content),
                "Bearer " + token);
        String otherToken = registerAndLogin();
        mockMvc.perform(get("/api/attachments/" + attId + "/download")
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/attachments/" + attId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void uploadToMissingTaskRejected() throws Exception {
        mockMvc.perform(multipart("/api/tasks/not-exist-id/attachments")
                        .file(new MockMultipartFile("file", "a.txt", "text/plain", "x".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }
}
