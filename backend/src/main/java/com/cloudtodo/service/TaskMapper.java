package com.cloudtodo.service;

import com.cloudtodo.dto.ListDto;
import com.cloudtodo.dto.StepDto;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.entity.TaskStep;
import com.cloudtodo.entity.TodoList;
import com.cloudtodo.entity.TodoTask;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
/**
 * 实体 -> DTO 映射。
 */
@Component
@RequiredArgsConstructor
public class TaskMapper {

    /** 任务实体转 DTO（标签引用由调用方批量装载传入，避免逐个任务懒加载） */
    public TaskDto toDto(TodoTask t, List<String> tagIds, List<TaskStep> steps, int attachmentCount) {
        return new TaskDto(
                t.getId(),
                t.getList() == null ? null : t.getList().getId(),
                t.getList() == null ? null : t.getList().getName(),
                t.getTitle(),
                t.getNotes(),
                t.getDueDate(),
                t.getDueTime(),
                t.getDueEndTime(),
                t.getReminderAt(),
                t.isImportant(),
                t.getMyDayDate(),
                t.isCompleted(),
                t.getCompletedAt(),
                t.isDeleted(),
                t.getRepeatType() == null ? "NONE" : t.getRepeatType().name(),
                t.getRepeatInterval(),
                t.getSortOrder(),
                tagIds == null ? List.of() : List.copyOf(tagIds),
                steps == null ? List.of() : steps.stream().map(this::toDto).toList(),
                attachmentCount,
                t.getCreatedAt(),
                t.getUpdatedAt());
    }

    /** 步骤实体转 DTO */
    public StepDto toDto(TaskStep s) {
        return new StepDto(s.getId(), s.getTask().getId(), s.getTitle(), s.isCompleted(),
                s.getSortOrder(), s.getCreatedAt(), s.getUpdatedAt());
    }

    /** 清单实体转 DTO */
    public ListDto toDto(TodoList l) {
        return new ListDto(l.getId(), l.getName(), l.getCreatedAt(), l.getUpdatedAt(), l.isDeleted(),
                l.getFolderId(), l.getColor(), l.getIcon());
    }

    /** 分组实体转 DTO */
    public com.cloudtodo.dto.FolderDto toDto(com.cloudtodo.entity.Folder f) {
        return new com.cloudtodo.dto.FolderDto(f.getId(), f.getName(), f.getSortOrder(),
                f.isDeleted(), f.getCreatedAt(), f.getUpdatedAt());
    }

    /** 标签实体转 DTO */
    public com.cloudtodo.dto.TagDto toDto(com.cloudtodo.entity.Tag t) {
        return new com.cloudtodo.dto.TagDto(t.getId(), t.getName(), t.isDeleted(),
                t.getCreatedAt(), t.getUpdatedAt());
    }

    /** 计算重复任务的下一个截止日期 */
    public LocalDate nextDueDate(LocalDate base, com.cloudtodo.entity.RepeatType type, int interval) {
        return switch (type) {
            case DAILY -> base.plusDays(interval);
            case WEEKLY -> base.plusWeeks(interval);
            case MONTHLY -> base.plusMonths(interval);
            case YEARLY -> base.plusYears(interval);
            case NONE -> null;
        };
    }

    /** 按相同周期平移提醒时间 */
    public LocalDateTime shiftReminder(LocalDateTime reminder, LocalDate baseDue, LocalDate nextDue) {
        if (reminder == null || nextDue == null) {
            return null;
        }
        Duration offset = Duration.between(baseDue.atStartOfDay(), reminder);
        return nextDue.atStartOfDay().plus(offset);
    }
}
