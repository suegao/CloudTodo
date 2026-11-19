package com.cloudtodo.service;

import com.cloudtodo.dto.StepDto;
import com.cloudtodo.entity.TaskStep;
import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.TaskStepRepository;
import com.cloudtodo.repository.TodoTaskRepository;
import com.cloudtodo.util.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务步骤（子清单）服务。
 */
@Service
@RequiredArgsConstructor
public class TaskStepService {

    private final TaskStepRepository stepRepository;
    private final TodoTaskRepository taskRepository;
    private final CurrentUserService currentUserService;

    @Transactional(readOnly = true)
    public java.util.List<StepDto> listForTask(String taskId) {
        User user = currentUserService.get();
        TodoTask task = getOwnedTask(taskId, user.getId());
        return stepRepository.findByTaskIdAndDeletedFalseOrderBySortOrderAscCreatedAtAsc(task.getId())
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public StepDto add(String taskId, StepDto.StepRequest req) {
        User user = currentUserService.get();
        TodoTask task = getOwnedTask(taskId, user.getId());
        TaskStep step = TaskStep.builder()
                .task(task)
                .title(req.title().trim())
                .completed(req.completed())
                .sortOrder(req.sortOrder())
                .deleted(false)
                .build();
        return toDto(stepRepository.save(step));
    }

    @Transactional
    public StepDto update(String id, StepDto.StepRequest req) {
        TaskStep step = getOwned(id);
        if (req.title() != null && !req.title().isBlank()) {
            step.setTitle(req.title().trim());
        }
        step.setCompleted(req.completed());
        if (req.sortOrder() != null) {
            step.setSortOrder(req.sortOrder());
        }
        return toDto(stepRepository.save(step));
    }

    @Transactional
    public void delete(String id) {
        TaskStep step = getOwned(id);
        step.setDeleted(true);
        stepRepository.save(step);
    }

    private TodoTask getOwnedTask(String taskId, String userId) {
        return taskRepository.findByIdAndUserId(taskId, userId)
                .orElseThrow(() -> new NotFoundException("任务不存在: " + taskId));
    }

    private TaskStep getOwned(String id) {
        User user = currentUserService.get();
        return stepRepository.findByIdAndTaskUserId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("步骤不存在: " + id));
    }

    private StepDto toDto(TaskStep s) {
        return new StepDto(s.getId(), s.getTask().getId(), s.getTitle(), s.isCompleted(),
                s.getSortOrder(), s.getCreatedAt(), s.getUpdatedAt());
    }
}
