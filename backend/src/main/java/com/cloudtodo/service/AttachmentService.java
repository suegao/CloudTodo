package com.cloudtodo.service;

import com.cloudtodo.dto.AttachmentDto;
import com.cloudtodo.entity.Attachment;
import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.AttachmentRepository;
import com.cloudtodo.repository.TodoTaskRepository;
import com.cloudtodo.storage.StorageService;
import com.cloudtodo.storage.StorageType;
import com.cloudtodo.util.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 附件服务：文件上传 / 下载 / 删除。
 * 底层通过 StorageService 抽象同时支持 本地磁盘 与 MinIO 对象存储。
 */
@Service
@RequiredArgsConstructor
public class AttachmentService {

    private final AttachmentRepository attachmentRepository;
    private final TodoTaskRepository taskRepository;
    private final StorageService storageService;
    private final CurrentUserService currentUserService;

    /** 上传任务附件 */
    @Transactional
    public AttachmentDto upload(String taskId, MultipartFile file) throws IOException {
        User user = currentUserService.get();
        TodoTask task = taskRepository.findByIdAndUserId(taskId, user.getId())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + taskId));
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("上传文件不能为空");
        }
        String originalName = file.getOriginalFilename() == null ? "unnamed" : file.getOriginalFilename();
        String key = buildKey(originalName);
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType();

        try (InputStream in = file.getInputStream()) {
            storageService.put(key, in, file.getSize(), contentType);
        }

        Attachment attachment = Attachment.builder()
                .task(task)
                .user(user)
                .originalName(originalName)
                .contentType(contentType)
                .size(file.getSize())
                .storageType(storageService.getType())
                .storageKey(key)
                .deleted(false)
                .build();
        attachment = attachmentRepository.save(attachment);
        return toDto(attachment, true);
    }

    @Transactional(readOnly = true)
    public List<AttachmentDto> listForTask(String taskId) {
        User user = currentUserService.get();
        taskRepository.findByIdAndUserId(taskId, user.getId())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + taskId));
        return attachmentRepository.findByTaskIdAndDeletedFalseOrderByCreatedAtAsc(taskId).stream()
                .map(a -> toDto(a, true))
                .toList();
    }

    /** 获取附件（供下载），返回实体；已删除的附件返回 404 */
    @Transactional(readOnly = true)
    public Attachment getForDownload(String id) {
        User user = currentUserService.get();
        return attachmentRepository.findByIdAndTaskUserId(id, user.getId())
                .filter(a -> !a.isDeleted())
                .orElseThrow(() -> new NotFoundException("附件不存在: " + id));
    }

    @Transactional
    public void delete(String id) throws IOException {
        User user = currentUserService.get();
        Attachment attachment = attachmentRepository.findByIdAndTaskUserId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("附件不存在: " + id));
        attachment.setDeleted(true);
        attachmentRepository.save(attachment);
        try {
            storageService.delete(attachment.getStorageKey());
        } catch (Exception e) {
            // 物理文件删除失败不影响软删除记录
        }
    }

    public StorageService storage() {
        return storageService;
    }

    /** 彻底清除任务的附件：记录软删除保留（不可再下载），物理文件删除以回收存储 */
    @Transactional
    public void purgeForTask(String taskId) {
        List<Attachment> list = attachmentRepository.findByTaskId(taskId);
        for (Attachment a : list) {
            a.setDeleted(true);
            try {
                storageService.delete(a.getStorageKey());
            } catch (Exception e) {
                // 物理文件删除失败不影响记录清除标记
            }
        }
        attachmentRepository.saveAll(list);
    }

    /** MinIO 模式下生成预签名下载地址 */
    public String downloadUrlFor(Attachment a) {
        if (a.getStorageType() == StorageType.MINIO) {
            try {
                return storageService.createDownloadUrl(a.getStorageKey(), a.getContentType(), a.getOriginalName());
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    public AttachmentDto toDto(Attachment a, boolean withUrl) {
        return new AttachmentDto(a.getId(), a.getTask().getId(), a.getOriginalName(),
                a.getContentType(), a.getSize(), a.getStorageType(), a.getCreatedAt(),
                withUrl ? downloadUrlFor(a) : null, a.isDeleted());
    }

    /** 生成存储键：yyyy/MM/<uuid>.<ext> */
    private String buildKey(String originalName) {
        LocalDate now = LocalDate.now();
        String ext = "";
        int dot = originalName.lastIndexOf('.');
        if (dot > 0 && dot < originalName.length() - 1) {
            ext = originalName.substring(dot).toLowerCase(Locale.ROOT);
            if (ext.length() > 12) {
                ext = ext.substring(0, 12);
            }
        }
        return String.format("%04d/%02d/%s%s", now.getYear(), now.getMonthValue(), UUID.randomUUID(), ext);
    }
}
