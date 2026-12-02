package com.cloudtodo.dto;

import com.cloudtodo.entity.Priority;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 同步协议 DTO。
 * pull: GET /api/sync/changes?since=<ISO 时间> 拉取自该时刻后的全部变更（含软删除）。
 * push: POST /api/sync/push 批量上报本地变更，服务端按 updatedAt 做最后写入优先(LWW)。
 */
public final class SyncDtos {

    private SyncDtos() {
    }

    /** 拉取变更响应：serverTime 为本次水位线，客户端下次 pull 以此作为 since */
    public record SyncChangesResponse(@Schema(description = "服务端当前时间；客户端下次以此作为 since 水位线", example = "2026-12-02T08:00:00Z") Instant serverTime,
                                      List<ListDto> lists,
                                      List<FolderDto> folders,
                                      List<TagDto> tags,
                                      List<TaskDto> tasks,
                                      List<StepDto> steps,
                                      List<AttachmentDto> attachments,
                                      List<HabitDto> habits,
                                      List<HabitCheckinDto> habitCheckins,
                                      List<FocusSessionDto> focusSessions) {
    }

    /** 批量上报请求 */
    public record PushRequest(List<ListUpsert> lists,
                              List<FolderUpsert> folders,
                              List<TagUpsert> tags,
                              List<TaskUpsert> tasks,
                              List<StepUpsert> steps,
                              List<HabitUpsert> habits,
                              List<HabitCheckinUpsert> habitCheckins,
                              List<FocusSessionUpsert> focusSessions) {

        public PushRequest {
            if (lists == null) lists = List.of();
            if (folders == null) folders = List.of();
            if (tags == null) tags = List.of();
            if (tasks == null) tasks = List.of();
            if (steps == null) steps = List.of();
            if (habits == null) habits = List.of();
            if (habitCheckins == null) habitCheckins = List.of();
            if (focusSessions == null) focusSessions = List.of();
        }
    }

    /** 清单上报项：deleted=true 表示软删除，updatedAt 参与服务端 LWW 判定 */
    public record ListUpsert(String id, String name, boolean deleted, Instant updatedAt,
                             String folderId, String color, String icon) {
    }

    /** 分组上报项 */
    public record FolderUpsert(String id, String name, Double sortOrder, boolean deleted, Instant updatedAt) {
    }

    /** 标签上报项；name 为空且未标记删除时视为参数不完整 */
    public record TagUpsert(String id, String name, boolean deleted, Instant updatedAt) {
    }

    /** 任务上报项；日期字段为结构化类型（客户端本地已解析完成） */
    public record TaskUpsert(String id, String listId, String title, String notes,
                             LocalDate dueDate, LocalTime dueTime, LocalTime dueEndTime,
                             LocalDateTime reminderAt,
                             Boolean important, Priority priority, LocalDate myDayDate, boolean completed,
                             String repeatType, Integer repeatInterval, String repeatWeekdays,
                             Integer repeatDayOfMonth, LocalDate repeatUntil, Integer repeatCount,
                             Integer repeatOccurrence, Double sortOrder,
                             List<String> tagIds,
                             boolean deleted, boolean purged, Instant updatedAt) {
    }

    /** 步骤上报项；taskId 必须已同步存在，否则整条拒绝 */
    public record StepUpsert(String id, String taskId, String title, boolean completed,
                             Double sortOrder, boolean deleted, Instant updatedAt) {
    }

    /** 习惯上报项；archived 与 deleted 均参与同步。 */
    public record HabitUpsert(String id, String name, String icon, String color,
                              boolean archived, boolean deleted, Instant updatedAt) {
    }

    /** 习惯打卡上报项；checkinDate 为客户端本地日期。 */
    public record HabitCheckinUpsert(String id, String habitId, LocalDate checkinDate,
                                     boolean completed, Instant checkedAt,
                                     boolean deleted, Instant updatedAt) {
    }

    /** 专注记录上报项；status 使用字符串以便非法值进入 conflicts。 */
    public record FocusSessionUpsert(String id, String taskId, LocalDate focusDate,
                                     Instant startedAt, Instant endedAt,
                                     int plannedDurationSeconds, int actualDurationSeconds,
                                     String status, boolean deleted, Instant updatedAt) {
    }

    /** 批量上报响应：被拒绝的项（服务端版本更新，客户端需重新拉取） */
    public record PushResponse(@Schema(description = "服务端当前时间；客户端下次以此作为 since 水位线", example = "2026-12-02T08:00:00Z") Instant serverTime,
                             @Schema(description = "冲突项列表；服务端版本较新的上报项被拒绝，客户端需重新拉取覆盖本地") List<ConflictItem> conflicts) {
    }

    /** 单条冲突：type 为实体类型（folder/list/task/step），reason 为拒绝原因 */
    public record ConflictItem(@Schema(description = "实体类型", allowableValues = {"folder", "list", "tag", "task", "step", "habit", "habit_checkin", "focus_session"}, example = "task") String type,
                                 @Schema(description = "冲突实体的 id", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6") String id,
                                 @Schema(description = "拒绝原因", example = "服务端版本较新") String reason) {
    }
}
