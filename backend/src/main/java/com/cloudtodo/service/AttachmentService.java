package com.cloudtodo.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import com.cloudtodo.commercial.service.EntitlementService;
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
import lombok.extern.slf4j.Slf4j;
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
@Slf4j
@Service
@RequiredArgsConstructor
public class AttachmentService {
    private static Instant toInstant(LocalDateTime v) { return v == null ? null : v.toInstant(ZoneOffset.UTC); }

    private final AttachmentRepository attachmentRepository;
    private final TodoTaskRepository taskRepository;
    private final StorageService storageService;
    private final CurrentUserService currentUserService;
    private final EntitlementService entitlementService;

    /** 上传任务附件：写入存储后落库存元数据 */
    @Transactional
    public AttachmentDto upload(String taskId, MultipartFile file) throws IOException {
        User user = currentUserService.get();
        log.info("上传附件 userId={} taskId={} fileName={} size={}", user.getId(), taskId,
                file == null ? null : file.getOriginalFilename(), file == null ? 0 : file.getSize());
        TodoTask task = taskRepository.findByExternalIdAndUserExternalId(taskId, user.getId())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + taskId));
        if (task.getPurged()) {
            throw new NotFoundException("任务已彻底删除，不能上传附件: " + taskId);
        }
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("上传文件不能为空");
        }
        entitlementService.checkStorageQuota(user.getId(), file.getSize());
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
        log.info("上传附件完成 attachmentId={} storageType={} storageKey={}", attachment.getId(),
                attachment.getStorageType(), attachment.getStorageKey());
        return toDto(attachment, true);
    }

    /** 任务的附件列表 */
    @Transactional(readOnly = true)
    public List<AttachmentDto> listForTask(String taskId) {
        User user = currentUserService.get();
        TodoTask task = taskRepository.findByExternalIdAndUserExternalId(taskId, user.getId())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + taskId));
        List<AttachmentDto> result = attachmentRepository.findByTaskIdAndDeletedFalseOrderByCreateTimeAsc(task.getIdInternal()).stream()
                .map(a -> toDto(a, true))
                .toList();
        log.info("查询任务附件 userId={} taskId={} 返回 {} 条", user.getId(), taskId, result.size());
        return result;
    }

    /** 获取附件（供下载），返回实体；已删除的附件返回 404 */
    @Transactional(readOnly = true)
    public Attachment getForDownload(String id) {
        User user = currentUserService.get();
        return attachmentRepository.findByExternalIdAndTaskUserExternalId(id, user.getId())
                .filter(a -> !a.getDeleted())
                .orElseThrow(() -> new NotFoundException("附件不存在: " + id));
    }

    /** 删除附件（软删除记录 + 物理文件尽力删除） */
    @Transactional
    public void delete(String id) throws IOException {
        User user = currentUserService.get();
        log.info("删除附件 userId={} attachmentId={}", user.getId(), id);
        Attachment attachment = attachmentRepository.findByExternalIdAndTaskUserExternalId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("附件不存在: " + id));
        attachment.setDeleted(true);
        attachmentRepository.save(attachment);
        try {
            storageService.delete(attachment.getStorageKey());
        } catch (Exception e) {
            log.warn("物理文件删除失败 attachmentId={} storageKey={}: {}", attachment.getId(),
                    attachment.getStorageKey(), e.getMessage());
        }
        log.info("删除附件完成 attachmentId={} storageKey={}", attachment.getId(), attachment.getStorageKey());
    }

    /** 暴露存储实现供 SystemController 查询存储信息 */
    public StorageService storage() {
        return storageService;
    }

    /** 彻底清除任务的附件：记录软删除保留（不可再下载），物理文件删除以回收存储 */
    @Transactional
    public void purgeForTask(Long taskId) {
        List<Attachment> list = attachmentRepository.findByTaskId(taskId);
        for (Attachment a : list) {
            a.setDeleted(true);
            try {
                storageService.delete(a.getStorageKey());
            } catch (Exception e) {
                log.warn("彻底清除附件物理文件失败 attachmentId={} storageKey={}: {}", a.getId(),
                        a.getStorageKey(), e.getMessage());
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
                log.warn("生成 MinIO 预签名下载地址失败 attachmentId={} storageKey={}: {}", a.getId(),
                        a.getStorageKey(), e.getMessage());
                return null;
            }
        }
        return null;
    }

    /** 实体转 DTO；withUrl 控制是否生成 MinIO 预签名下载地址 */
    public AttachmentDto toDto(Attachment a, boolean withUrl) {
        return new AttachmentDto(a.getId(), a.getTask().getId(), a.getOriginalName(),
                a.getContentType(), a.getSize(), a.getStorageType(), toInstant(a.getCreateTime()),
                withUrl ? downloadUrlFor(a) : null, a.getDeleted());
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
