package com.cloudtodo.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 同步协议 DTO。
 * pull: GET /api/sync/changes?since=<ISO 时间> 拉取自该时刻后的全部变更（含软删除）。
 * push: POST /api/sync/push 批量上报本地变更，服务端按 updatedAt 做最后写入优先(LWW)。
 */
public final class SyncDtos {

    private SyncDtos() {
    }

    /** 拉取变更响应 */
    public record SyncChangesResponse(Instant serverTime,
                                      List<ListDto> lists,
                                      List<FolderDto> folders,
                                      List<TaskDto> tasks,
                                      List<StepDto> steps,
                                      List<AttachmentDto> attachments) {
    }

    /** 批量上报请求 */
    public record PushRequest(List<ListUpsert> lists,
                              List<FolderUpsert> folders,
                              List<TaskUpsert> tasks,
                              List<StepUpsert> steps) {

        public PushRequest {
            if (lists == null) lists = List.of();
            if (folders == null) folders = List.of();
            if (tasks == null) tasks = List.of();
            if (steps == null) steps = List.of();
        }
    }

    public record ListUpsert(String id, String name, boolean deleted, Instant updatedAt,
                             String folderId, String color, String icon) {
    }

    public record FolderUpsert(String id, String name, Double sortOrder, boolean deleted, Instant updatedAt) {
    }

    public record TaskUpsert(String id, String listId, String title, String notes,
                             LocalDate dueDate, LocalDateTime reminderAt,
                             boolean important, LocalDate myDayDate, boolean completed,
                             String repeatType, Integer repeatInterval, Double sortOrder,
                             boolean deleted, Instant updatedAt) {
    }

    public record StepUpsert(String id, String taskId, String title, boolean completed,
                             Double sortOrder, boolean deleted, Instant updatedAt) {
    }

    /** 批量上报响应：被拒绝的项（服务端版本更新，客户端需重新拉取） */
    public record PushResponse(Instant serverTime, List<ConflictItem> conflicts) {
    }

    public record ConflictItem(String type, String id, String reason) {
    }
}
