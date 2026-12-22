package com.cloudtodo.service;

import com.cloudtodo.dto.FocusSessionDto;
import com.cloudtodo.entity.FocusSession;
import com.cloudtodo.entity.FocusStatus;
import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.ConflictException;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.FocusSessionRepository;
import com.cloudtodo.repository.TodoTaskRepository;
import com.cloudtodo.util.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/** 专注记录服务；活动计时器由客户端本地维护，这里只保存已结束记录。 */
@Service
@RequiredArgsConstructor
public class FocusSessionService {

    private final FocusSessionRepository sessionRepository;
    private final TodoTaskRepository taskRepository;
    private final CurrentUserService currentUserService;
    private final FocusHabitMapper mapper;

    @Transactional(readOnly = true)
    public List<FocusSessionDto> list(LocalDate from, LocalDate to, String taskId) {
        User user = currentUserService.get();
        if (from == null || to == null || from.isAfter(to)) {
            throw new IllegalArgumentException("日期区间不合法");
        }
        return sessionRepository.findForUser(user.getIdInternal(), from, to, taskId)
                .stream().map(mapper::toDto).toList();
    }

    @Transactional
    public FocusSessionDto create(FocusSessionDto.FocusSessionRequest req) {
        User user = currentUserService.get();
        validate(req);
        String id = req.id() == null || req.id().isBlank() ? null : req.id();
        if (id != null && sessionRepository.findByExternalId(id).isPresent()) {
            throw new ConflictException("专注记录 id 已存在: " + id);
        }

        TodoTask task = null;
        if (req.taskId() != null && !req.taskId().isBlank()) {
            task = taskRepository.findByExternalIdAndUserExternalId(req.taskId(), user.getId())
                    .filter(t -> !Boolean.TRUE.equals(t.getDeleted()))
                    .orElseThrow(() -> new NotFoundException("任务不存在: " + req.taskId()));
        }
        String taskTitle = task == null ? "自由专注" : task.getTitle();
        FocusSession session = sessionRepository.save(FocusSession.builder()
                .externalId(id)
                .user(user)
                .task(task)
                .taskTitle(taskTitle)
                .focusDate(req.focusDate())
                .startedAt(toUtc(req.startedAt()))
                .endedAt(toUtc(req.endedAt()))
                .plannedDurationSeconds(req.plannedDurationSeconds())
                .actualDurationSeconds(req.actualDurationSeconds())
                .focusStatus(req.status())
                .deleted(false)
                .build());
        return mapper.toDto(session);
    }

    private void validate(FocusSessionDto.FocusSessionRequest req) {
        if (req.plannedDurationSeconds() < 60 || req.plannedDurationSeconds() > 7200) {
            throw new IllegalArgumentException("计划专注时长需在 60–7200 秒之间");
        }
        if (req.actualDurationSeconds() < 0 || req.actualDurationSeconds() > 86400) {
            throw new IllegalArgumentException("实际专注时长需在 0–86400 秒之间");
        }
        if (req.endedAt().isBefore(req.startedAt())) {
            throw new IllegalArgumentException("结束时间不能早于开始时间");
        }
        if (req.status() != FocusStatus.COMPLETED && req.status() != FocusStatus.STOPPED) {
            throw new IllegalArgumentException("专注状态不正确");
        }
    }

    private static LocalDateTime toUtc(Instant value) {
        return LocalDateTime.ofInstant(value, ZoneOffset.UTC);
    }
}
