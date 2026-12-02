package com.cloudtodo.service;

import com.cloudtodo.dto.ListDto;
import com.cloudtodo.dto.StepDto;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.entity.Priority;
import com.cloudtodo.entity.Tag;
import com.cloudtodo.repository.TagRepository;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.cloudtodo.entity.TaskStep;
import com.cloudtodo.entity.TodoList;
import com.cloudtodo.entity.TodoTask;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
/**
 * 实体 -> DTO 映射。
 */
@Component
@RequiredArgsConstructor
public class TaskMapper {
    private final TagRepository tagRepository;
    private static Instant toInstant(LocalDateTime value) { return value == null ? null : value.toInstant(ZoneOffset.UTC); }
    private List<String> externalTagIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        Map<Long, String> names = tagRepository.findAllById(ids).stream().collect(Collectors.toMap(Tag::getIdInternal, Tag::getExternalId));
        return ids.stream().map(names::get).filter(java.util.Objects::nonNull).distinct().toList();
    }


    /** 任务实体转 DTO（标签引用由调用方批量装载传入，避免逐个任务懒加载） */
    public TaskDto toDto(TodoTask t, List<Long> tagIds, List<TaskStep> steps, int attachmentCount) {
        Priority priority = t.getPriority() == null ? Priority.NONE : t.getPriority();
        return new TaskDto(
                t.getExternalId(),
                t.getList() == null ? null : t.getList().getExternalId(),
                t.getList() == null ? null : t.getList().getName(),
                t.getTitle(),
                t.getNotes(),
                t.getDueDate(),
                t.getDueTime(),
                t.getDueEndTime(),
                t.getReminderAt(),
                priority == Priority.HIGH || (priority == Priority.NONE && t.getImportant()),
                priority,
                t.getMyDayDate(),
                t.getCompleted(),
                toInstant(t.getCompletedAt()),
                t.getDeleted(),
                t.getPurged(),
                t.getRepeatType() == null ? "NONE" : t.getRepeatType().name(),
                t.getRepeatInterval(),
                t.getRepeatWeekdays(),
                t.getRepeatDayOfMonth(),
                t.getRepeatUntil(),
                t.getRepeatCount(),
                Math.max(1, t.getRepeatOccurrence()),
                t.getSortOrder(),
                externalTagIds(tagIds),
                steps == null ? List.of() : steps.stream().map(this::toDto).toList(),
                attachmentCount,
                toInstant(t.getCreateTime()),
                toInstant(t.getUpdateTime()));
    }

    /** 步骤实体转 DTO */
    public StepDto toDto(TaskStep s) {
        return new StepDto(s.getExternalId(), s.getTask().getExternalId(), s.getTitle(), s.getCompleted(), s.getDeleted(),
                s.getSortOrder(), toInstant(s.getCreateTime()), toInstant(s.getUpdateTime()));
    }

    /** 清单实体转 DTO */
    public ListDto toDto(TodoList l) {
        return new ListDto(l.getExternalId(), l.getName(), toInstant(l.getCreateTime()), toInstant(l.getUpdateTime()), l.getDeleted(),
                l.getFolder() == null ? null : l.getFolder().getExternalId(), l.getColor(), l.getIcon());
    }

    /** 分组实体转 DTO */
    public com.cloudtodo.dto.FolderDto toDto(com.cloudtodo.entity.Folder f) {
        return new com.cloudtodo.dto.FolderDto(f.getExternalId(), f.getName(), f.getSortOrder(),
                f.getDeleted(), toInstant(f.getCreateTime()), toInstant(f.getUpdateTime()));
    }

    /** 标签实体转 DTO */
    public com.cloudtodo.dto.TagDto toDto(com.cloudtodo.entity.Tag t) {
        return new com.cloudtodo.dto.TagDto(t.getExternalId(), t.getName(), t.getDeleted(),
                toInstant(t.getCreateTime()), toInstant(t.getUpdateTime()));
    }
}
