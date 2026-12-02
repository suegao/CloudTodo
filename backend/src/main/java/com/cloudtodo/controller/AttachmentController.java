package com.cloudtodo.controller;

import com.cloudtodo.dto.AttachmentDto;
import com.cloudtodo.entity.Attachment;
import com.cloudtodo.service.AttachmentService;
import com.cloudtodo.storage.StorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 附件上传 / 下载（本地存储流式下载；MinIO 返回预签名 URL）。
 */
@Tag(name = "附件管理")
@RestController
@RequiredArgsConstructor
public class AttachmentController {

    private final AttachmentService attachmentService;
    private final StorageService storageService;

    /** 上传附件到指定任务（单文件字段名 file，上限 200MB） */
    @Operation(summary = "上传任务附件", description = "使用 multipart/form-data 上传，文件字段名为 file；单个文件最大 200MB，整个请求最大 220MB。空文件返回 400。")
    @PostMapping(consumes = "multipart/form-data", value = "/api/tasks/{taskId}/attachments")
    public ResponseEntity<AttachmentDto> upload(@PathVariable String taskId,
                                                @RequestParam("file") MultipartFile file) throws Exception {
        AttachmentDto dto = attachmentService.upload(taskId, file);
        return ResponseEntity.ok(dto);
    }

    /** 任务的附件列表 */
    @GetMapping("/api/tasks/{taskId}/attachments")
    public List<AttachmentDto> list(@PathVariable String taskId) {
        return attachmentService.listForTask(taskId);
    }

    /** 流式下载附件（Content-Disposition 带原始文件名，中文经 UTF-8 编码） */
    @GetMapping("/api/attachments/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable String id) throws Exception {
        Attachment attachment = attachmentService.getForDownload(id);
        InputStream in = storageService.get(attachment.getStorageKey());
        String encodedName = URLEncoder.encode(attachment.getOriginalName(), StandardCharsets.UTF_8).replace("+", "%20");
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        attachment.getContentType() == null ? "application/octet-stream" : attachment.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedName);
        if (attachment.getSize() > 0) {
            builder.contentLength(attachment.getSize());
        }
        return builder.body(new InputStreamResource(in));
    }

    /** 删除附件（软删除记录并尽力删除物理文件） */
    @DeleteMapping("/api/attachments/{id}")
    public void delete(@PathVariable String id) throws Exception {
        attachmentService.delete(id);
    }
}
