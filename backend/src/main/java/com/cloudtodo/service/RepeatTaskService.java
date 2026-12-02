package com.cloudtodo.service;

import com.cloudtodo.entity.Priority;
import com.cloudtodo.entity.RepeatType;
import com.cloudtodo.entity.TaskStep;
import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.TaskStepRepository;
import com.cloudtodo.repository.TodoTaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 重复任务共享服务：统一处理完成态转换、下一次任务生成、重复规则校验与日期推进。
 * REST complete、REST PUT、REST create、sync push 均通过同一完成逻辑；已有任务先取悲观锁。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RepeatTaskService {

    private final TodoTaskRepository taskRepository;
    private final TaskStepRepository stepRepository;

    /** 按 id 加锁后设置完成状态，供 complete/reopen/batch 使用。 */
    @Transactional
    public TodoTask setCompleted(String taskId, User user, boolean completed) {
        TodoTask task = taskRepository.findByExternalIdForUpdate(taskId)
                .filter(t -> t.getUser().getId().equals(user.getId()) && !t.getDeleted() && !t.getPurged())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + taskId));
        return applyCompletion(task, user, completed);
    }

    /**
     * 应用完成态转换。调用方必须已持有任务行锁（或正持有刚插入任务的事务锁）。
     * 同一 repeatSourceId 只允许生成一个下一次任务，complete -> reopen -> complete 不会重复生成。
     */
    @Transactional
    public TodoTask applyCompletion(TodoTask task, User user, boolean completed) {
        if (completed) {
            if (task.getCompleted()) {
                return taskRepository.save(task);
            }
            task.setCompleted(true);
            task.setCompletedAt(java.time.LocalDateTime.now(java.time.ZoneOffset.UTC));
            task = taskRepository.save(task);
            spawnNextOccurrence(task, user);
            return task;
        }
        task.setCompleted(false);
        task.setCompletedAt(null);
        return taskRepository.save(task);
    }

    /** 规范化 ISO 星期列表（1=周一 ... 7=周日），空值表示未指定。 */
    public String normalizeWeekdays(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        Set<Integer> weekdays = new LinkedHashSet<>();
        for (String part : value.split(",", -1)) {
            if (part.isBlank()) {
                throw new IllegalArgumentException("repeatWeekdays 格式不正确，应为逗号分隔的 ISO 星期数字 1-7");
            }
            int day;
            try {
                day = Integer.parseInt(part.trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("repeatWeekdays 格式不正确，应为逗号分隔的 ISO 星期数字 1-7");
            }
            if (day < 1 || day > 7) {
                throw new IllegalArgumentException("repeatWeekdays 星期必须在 1-7 之间");
            }
            weekdays.add(day);
        }
        return weekdays.stream().sorted().map(String::valueOf).collect(Collectors.joining(","));
    }

    /** WEEKDAYS 旧客户端别名统一映射为 DAILY + 1..5。 */
    public String normalizeWeekdays(String value, String repeatType) {
        if (isWeekdaysAlias(repeatType)) {
            return "1,2,3,4,5";
        }
        return normalizeWeekdays(value);
    }

    public boolean isWeekdaysAlias(String repeatType) {
        return repeatType != null && "WEEKDAYS".equalsIgnoreCase(repeatType.trim());
    }

    /** 校验重复规则公共字段，并返回本次出现序号（从 1 开始）。 */
    public int validateAndNormalizeOccurrence(Integer repeatDayOfMonth, LocalDate repeatUntil,
                                              Integer repeatCount, Integer repeatOccurrence) {
        if (repeatDayOfMonth != null && (repeatDayOfMonth < 1 || repeatDayOfMonth > 31)) {
            throw new IllegalArgumentException("repeatDayOfMonth 必须在 1-31 之间");
        }
        if (repeatCount != null && repeatCount < 1) {
            throw new IllegalArgumentException("repeatCount 必须大于 0");
        }
        int occurrence = repeatOccurrence == null ? 1 : repeatOccurrence;
        if (occurrence < 1) {
            throw new IllegalArgumentException("repeatOccurrence 必须从 1 开始");
        }
        return occurrence;
    }

    /** 完成重复任务时生成下一次出现；仅追加一条，不补生成所有历史错过项。 */
    private void spawnNextOccurrence(TodoTask task, User user) {
        RepeatType type = task.getRepeatType() == null ? RepeatType.NONE : task.getRepeatType();
        if (type == RepeatType.NONE || taskRepository.existsByRepeatSourceId(task.getIdInternal())) {
            return;
        }
        if (task.getRepeatCount() != null && task.getRepeatOccurrence() >= task.getRepeatCount()) {
            return;
        }

        LocalDate baseDue = task.getDueDate() != null ? task.getDueDate() : LocalDate.now();
        LocalDate nextDue = nextDueDate(task, baseDue);
        if (nextDue == null || (task.getRepeatUntil() != null && nextDue.isAfter(task.getRepeatUntil()))) {
            return;
        }

        // 月/年重复在首次生成时固化原日号，避免 31 -> 28 -> 28 或闰日 -> 28 -> 28 漂移。
        Integer anchoredDay = task.getRepeatDayOfMonth();
        if (anchoredDay == null && (type == RepeatType.MONTHLY || type == RepeatType.YEARLY)) {
            anchoredDay = baseDue.getDayOfMonth();
        }

        Priority priority = task.getPriority() == null ? Priority.NONE : task.getPriority();
        TodoTask next = TodoTask.builder()
                .user(user)
                .list(task.getList())
                .title(task.getTitle())
                .notes(task.getNotes())
                .dueDate(nextDue)
                .dueTime(task.getDueTime())
                .dueEndTime(task.getDueEndTime())
                .reminderAt(shiftReminder(task.getReminderAt(), baseDue, nextDue))
                .important(priority == Priority.HIGH)
                .priority(priority)
                .repeatType(type)
                .repeatInterval(Math.max(1, task.getRepeatInterval()))
                .repeatWeekdays(task.getRepeatWeekdays())
                .repeatDayOfMonth(anchoredDay)
                .repeatUntil(task.getRepeatUntil())
                .repeatCount(task.getRepeatCount())
                .repeatOccurrence(task.getRepeatOccurrence() + 1)
                .repeatSourceId(task.getIdInternal())
                .sortOrder(task.getSortOrder())
                .tagIds(new ArrayList<>(task.getTagIds()))
                .deleted(false)
                .purged(false)
                .build();
        next = taskRepository.save(next);

        for (TaskStep step : stepRepository.findByTaskIdAndDeletedFalseOrderBySortOrderAscCreateTimeAsc(task.getIdInternal())) {
            stepRepository.save(TaskStep.builder()
                    .task(next)
                    .title(step.getTitle())
                    .completed(false)
                    .sortOrder(step.getSortOrder())
                    .deleted(false)
                    .build());
        }
        log.debug("重复任务生成下一次 taskId={} nextTaskId={} nextDue={} occurrence={}",
                task.getId(), next.getId(), nextDue, next.getRepeatOccurrence());
    }

    /** 按旧周期规则或新的星期/指定日规则计算严格晚于基准日的下一次日期。 */
    private LocalDate nextDueDate(TodoTask task, LocalDate baseDue) {
        RepeatType type = task.getRepeatType() == null ? RepeatType.NONE : task.getRepeatType();
        int interval = Math.max(1, task.getRepeatInterval());
        return switch (type) {
            case NONE -> null;
            case DAILY -> task.getRepeatWeekdays() == null
                    ? baseDue.plusDays(interval)
                    : nextSelectedWeekday(baseDue, task.getRepeatWeekdays(), interval);
            case WEEKLY -> task.getRepeatWeekdays() == null
                    ? baseDue.plusWeeks(interval)
                    : nextSelectedWeekday(baseDue, task.getRepeatWeekdays(), interval);
            case MONTHLY -> {
                LocalDate anchor = baseDue.plusMonths(interval);
                int day = task.getRepeatDayOfMonth() == null ? baseDue.getDayOfMonth() : task.getRepeatDayOfMonth();
                yield anchor.withDayOfMonth(Math.min(day, anchor.lengthOfMonth()));
            }
            case YEARLY -> {
                LocalDate anchor = baseDue.plusYears(interval);
                int day = task.getRepeatDayOfMonth() == null ? baseDue.getDayOfMonth() : task.getRepeatDayOfMonth();
                yield anchor.withDayOfMonth(Math.min(day, anchor.lengthOfMonth()));
            }
        };
    }

    /** 在每 interval 周的周期内查找下一个指定星期，以周一为周起点。 */
    private LocalDate nextSelectedWeekday(LocalDate baseDue, String repeatWeekdays, int interval) {
        Set<Integer> weekdays = new LinkedHashSet<>();
        for (String day : repeatWeekdays.split(",")) {
            weekdays.add(Integer.parseInt(day.trim()));
        }
        LocalDate epochMonday = LocalDate.of(1970, 1, 5);
        LocalDate weekStart = baseDue.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
        long weeks = ChronoUnit.WEEKS.between(epochMonday, weekStart);
        long cycleIndex = Math.floorDiv(weeks, interval);
        LocalDate cycleStart = epochMonday.plusWeeks(Math.multiplyExact(cycleIndex, interval));
        for (int cycleOffset = 0; cycleOffset < 2; cycleOffset++) {
            LocalDate candidateCycleStart = cycleStart.plusWeeks(Math.multiplyExact((long) cycleOffset, interval));
            for (int offset = 0; offset < 7; offset++) {
                LocalDate candidate = candidateCycleStart.plusDays(offset);
                if (candidate.isAfter(baseDue) && weekdays.contains(candidate.getDayOfWeek().getValue())) {
                    return candidate;
                }
            }
        }
        return null;
    }

    /** 提醒保持相对原截止日期的偏移，平移到下一次截止日期。 */
    private LocalDateTime shiftReminder(LocalDateTime reminder, LocalDate baseDue, LocalDate nextDue) {
        if (reminder == null) {
            return null;
        }
        Duration offset = Duration.between(baseDue.atStartOfDay(), reminder);
        return nextDue.atStartOfDay().plus(offset);
    }
}
