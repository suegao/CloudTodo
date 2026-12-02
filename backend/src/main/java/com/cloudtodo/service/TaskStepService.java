package com.cloudtodo.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import com.cloudtodo.dto.StepDto;
import com.cloudtodo.entity.TaskStep;
import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.TaskStepRepository;
import com.cloudtodo.repository.TodoTaskRepository;
import com.cloudtodo.util.CurrentUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务步骤（子清单）服务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TaskStepService {
    private static Instant toInstant(LocalDateTime v) { return v == null ? null : v.toInstant(ZoneOffset.UTC); }

    private final TaskStepRepository stepRepository;
    private final TodoTaskRepository taskRepository;
    private final CurrentUserService currentUserService;

    /** 任务的步骤列表（排序权重正序） */
    @Transactional(readOnly = true)
    public java.util.List<StepDto> listForTask(String taskId) {
        User user = currentUserService.get();
        TodoTask task = getOwnedTask(taskId, user.getId());
        java.util.List<StepDto> result = stepRepository.findByTaskIdAndDeletedFalseOrderBySortOrderAscCreateTimeAsc(task.getIdInternal())
                .stream()
                .map(this::toDto)
                .toList();
        log.info("查询任务步骤 userId={} taskId={} 返回 {} 条", user.getId(), taskId, result.size());
        return result;
    }

    /** 给任务新增步骤 */
    @Transactional
    public StepDto add(String taskId, StepDto.StepRequest req) {
        User user = currentUserService.get();
        log.info("新增步骤 userId={} taskId={} title={}", user.getId(), taskId, req.title());
        TodoTask task = getOwnedTask(taskId, user.getId());
        TaskStep step = TaskStep.builder()
                .task(task)
                .title(req.title().trim())
                .completed(req.completed())
                .sortOrder(req.sortOrder())
                .deleted(false)
                .build();
        StepDto dto = toDto(stepRepository.save(step));
        log.info("新增步骤完成 stepId={} taskId={}", dto.id(), dto.taskId());
        return dto;
    }

    /** 更新步骤（标题仅在非空白时覆盖；完成状态与排序权重按传入值覆盖） */
    @Transactional
    public StepDto update(String id, StepDto.StepRequest req) {
        log.info("更新步骤 stepId={} completed={}", id, req.completed());
        TaskStep step = getOwned(id);
        if (step.getTask().getPurged()) {
            throw new NotFoundException("任务已彻底删除，不能修改步骤: " + step.getTask().getId());
        }
        if (req.title() != null && !req.title().isBlank()) {
            step.setTitle(req.title().trim());
        }
        step.setCompleted(req.completed());
        if (req.sortOrder() != null) {
            step.setSortOrder(req.sortOrder());
        }
        StepDto dto = toDto(stepRepository.save(step));
        log.info("更新步骤完成 stepId={} taskId={}", dto.id(), dto.taskId());
        return dto;
    }

    /** 删除步骤（软删除，经同步传播） */
    @Transactional
    public void delete(String id) {
        log.info("删除步骤(软删除) stepId={}", id);
        TaskStep step = getOwned(id);
        step.setDeleted(true);
        stepRepository.save(step);
        log.info("删除步骤完成 stepId={} taskId={}", step.getId(), step.getTask().getId());
    }

    /** 按用户查找任务，不存在抛 404 */
    private TodoTask getOwnedTask(String taskId, String userId) {
        return taskRepository.findByExternalIdAndUserExternalId(taskId, userId)
                .filter(task -> !task.getPurged())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + taskId));
    }

    /** 按 id + 任务所属用户查找步骤，不存在抛 404 */
    private TaskStep getOwned(String id) {
        User user = currentUserService.get();
        return stepRepository.findByExternalIdAndTaskUserExternalId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("步骤不存在: " + id));
    }

    /** 实体转 DTO */
    private StepDto toDto(TaskStep s) {
        return new StepDto(s.getId(), s.getTask().getId(), s.getTitle(), s.getCompleted(), s.getDeleted(),
                s.getSortOrder(), toInstant(s.getCreateTime()), toInstant(s.getUpdateTime()));
    }
}
