package com.cloudtodo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 存储配额拦截测试：超限拦截新上传（403 STORAGE_QUOTA_EXCEEDED），但不拦截列表/下载/删除。 */
@SpringBootTest(properties = "cloudtodo.commercial.free-storage-quota-bytes=20")
class StorageQuotaFlowTest extends ApiTestBase {

    @Test
    void uploadExceedingQuotaBlocked_whileDownloadAndDeleteStillWork() throws Exception {
        String token = registerAndLogin();
        String listId = createList(token, "配额清单");
        String taskId = createTask(token, Map.of("title", "配额任务", "listId", listId));

        byte[] first = "012345678901".getBytes(StandardCharsets.UTF_8); // 12 bytes <= 20
        String attId = objectMapper.readTree(mockMvc.perform(multipart("/api/tasks/" + taskId + "/attachments")
                        .file(new MockMultipartFile("file", "a.txt", "text/plain", first))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // 第二次上传 12 bytes，12 + 12 = 24 > 20 -> 403 STORAGE_QUOTA_EXCEEDED
        mockMvc.perform(multipart("/api/tasks/" + taskId + "/attachments")
                        .file(new MockMultipartFile("file", "b.txt", "text/plain", first))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("STORAGE_QUOTA_EXCEEDED"));

        // 既有附件列表与下载不受影响
        mockMvc.perform(get("/api/tasks/" + taskId + "/attachments").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(attId));
        mockMvc.perform(get("/api/attachments/" + attId + "/download").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().bytes(first));

        // 删除旧附件腾出空间后可重新上传
        mockMvc.perform(delete("/api/attachments/" + attId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(multipart("/api/tasks/" + taskId + "/attachments")
                        .file(new MockMultipartFile("file", "b.txt", "text/plain", first))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }
}
