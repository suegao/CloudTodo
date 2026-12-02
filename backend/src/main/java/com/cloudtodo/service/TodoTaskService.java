package com.cloudtodo.service;

import com.cloudtodo.dto.ListDto;
import com.cloudtodo.dto.StepDto;
import com.cloudtodo.dto.TaskBatchRequest;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.entity.Attachment;
import com.cloudtodo.entity.Priority;
import com.cloudtodo.entity.RepeatType;
import com.cloudtodo.entity.TaskStep;
import com.cloudtodo.entity.Tag;
import com.cloudtodo.entity.TodoList;
import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.BadRequestException;
import com.cloudtodo.exception.ConflictException;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.AttachmentRepository;
import com.cloudtodo.repository.TagRepository;
import com.cloudtodo.repository.TaskStepRepository;
import com.cloudtodo.repository.TodoListRepository;
import com.cloudtodo.repository.TodoTaskRepository;
import com.cloudtodo.util.CurrentUserService;
import com.cloudtodo.util.DateUtil;
import com.cloudtodo.util.SmartParseUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 任务服务：微软 To Do 核心能力
 * - 智能视图：我的一天 / 重要 / 已计划 / 全部 / 已完成 / 指定清单 / 搜索
 * - 截止日期、提醒、星标、优先级、我的一天、重复规则（完成后自动生成下一次）
 * - 步骤子清单（全量替换语义）
 * - 软删除与批量操作（同步传播）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TodoTaskService {

    private final TodoTaskRepository taskRepository;
    private final TodoListRepository listRepository;
    private final TagRepository tagRepository;
    private final TaskStepRepository stepRepository;
    private final AttachmentRepository attachmentRepository;
    private final AttachmentService attachmentService;
    private final CurrentUserService currentUserService;
    private final TaskMapper mapper;
    private final RepeatTaskService repeatTaskService;

    // ==================== 查询 ====================

    /** 兼容旧调用方的智能视图查询。 */
    @Transactional(readOnly = true)
    public List<TaskDto> findForView(String listId, String tagId, boolean importantOnly, boolean myDayOnly,
                                     boolean plannedOnly, Boolean completed, String keyword) {
        return findForView(listId, tagId, importantOnly, myDayOnly, plannedOnly, completed, keyword, null);
    }

    /** 兼容旧调用方的智能视图查询（自定义排序）。 */
    @Transactional(readOnly = true)
    public List<TaskDto> findForView(String listId, String tagId, boolean importantOnly, boolean myDayOnly,
                                     boolean plannedOnly, Boolean completed, String keyword, String sort) {
        return findForView(listId, tagId, null, importantOnly, myDayOnly, plannedOnly, completed,
                keyword, null, null, sort);
    }

    /** 智能视图查询（默认 smart 排序）。 */
    @Transactional(readOnly = true)
    public List<TaskDto> findForView(String listId, String tagId, Priority priority, boolean importantOnly,
                                     boolean myDayOnly, boolean plannedOnly, Boolean completed, String keyword,
                                     LocalDate from, LocalDate to, String sort) {
        User user = currentUserService.get();
        log.info("查询任务视图 userId={} listId={} tagId={} priority={} importantOnly={} myDayOnly={} plannedOnly={} completed={} keyword={} sort={}",
                user.getId(), listId, tagId, priority, importantOnly, myDayOnly, plannedOnly, completed, keyword, sort);
        List<TodoTask> tasks = taskRepository.findForView(user.getIdInternal(), listId, tagId, priority, importantOnly, myDayOnly,
                plannedOnly, completed, from, to, LocalDate.now(), escapeLike(blankToNull(keyword)));
        List<TaskDto> result = enrich(applySort(tasks, sort));
        log.info("查询任务视图完成 userId={} sort={} 返回 {} 条", user.getId(), sort, result.size());
        return result;
    }

    /** 兼容旧调用方的按视图名查询。 */
    @Transactional(readOnly = true)
    public List<TaskDto> listByView(String view, String listId, String tagId, String q, Boolean completed,
                                    String sort, String from, String to) {
        return listByView(view, listId, tagId, null, q, completed, sort, from, to);
    }

    /**
     * 按视图名查询任务（Web Controller 与 MCP 工具共用，避免两处视图映射漂移）。
     *
     * @param view      myday=我的一天, important=重要, planned=已计划, all=所有,
     *                  completed=已完成, trash=回收站（deleted=true 且 purged=false）,
     *                  calendar=日历区间（需 from/to，YYYY-MM-DD）
     * @param priority  优先级过滤
     * @param from/to   日历区间，或普通视图的截止日期范围
     */
    @Transactional(readOnly = true)
    public List<TaskDto> listByView(String view, String listId, String tagId, Priority priority, String q,
                                    Boolean completed, String sort, String from, String to) {
        if ("trash".equalsIgnoreCase(view)) {
            return listTrash();
        }
        if ("calendar".equalsIgnoreCase(view)) {
            return findForCalendar(from, to, listId, tagId, q, priority, completed, sort);
        }
        LocalDate fromDate = DateUtil.parseDate(from);
        LocalDate toDate = DateUtil.parseDate(to);
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BadRequestException("日期区间起止颠倒: " + from + " > " + to);
        }
        boolean importantOnly = "important".equalsIgnoreCase(view);
        boolean myDayOnly = "myday".equalsIgnoreCase(view) || "my-day".equalsIgnoreCase(view);
        boolean plannedOnly = "planned".equalsIgnoreCase(view);
        Boolean completedFilter = completed != null
                ? completed
                : ("completed".equalsIgnoreCase(view) ? Boolean.TRUE : Boolean.FALSE);
        return findForView(listId, tagId, priority, importantOnly, myDayOnly, plannedOnly, completedFilter,
                q, fromDate, toDate, sort);
    }

    /** 兼容旧调用方的日历查询。 */
    @Transactional(readOnly = true)
    public List<TaskDto> findForCalendar(String from, String to, String sort) {
        return findForCalendar(from, to, null, null, null, null, null, sort);
    }

    /** 日历视图：截止日期落在 [from, to] 区间内，并尊重清单/标签/关键字/优先级/完成状态过滤。 */
    @Transactional(readOnly = true)
    public List<TaskDto> findForCalendar(String from, String to, String listId, String tagId, String q,
                                         Priority priority, Boolean completed, String sort) {
        User user = currentUserService.get();
        LocalDate start = DateUtil.parseDate(from);
        LocalDate end = DateUtil.parseDate(to);
        if (start == null || end == null) {
            throw new BadRequestException("日历视图需要 from/to 参数（格式 YYYY-MM-DD）");
        }
        if (start.isAfter(end)) {
            throw new BadRequestException("日历区间起止颠倒: " + from + " > " + to);
        }
        List<TodoTask> tasks = taskRepository.findForCalendar(user.getIdInternal(), start, end, listId, tagId,
                priority, completed, escapeLike(blankToNull(q)));
        return enrich(applySort(tasks, sort == null || sort.isBlank() ? "due" : sort));
    }

    /** 排序选项：smart(默认智能排序) / due / importance / alpha / created / manual */
    private List<TodoTask> applySort(List<TodoTask> tasks, String sort) {
        String normalized = sort == null || sort.isBlank() ? "smart" : sort.toLowerCase();
        Comparator<TodoTask> cmp = switch (normalized) {
            case "smart" -> smartComparator();
            case "due" -> Comparator.comparing(TodoTask::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(TodoTask::getDueTime, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(TodoTask::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder()));
            case "importance" -> Comparator.comparing(TodoTask::getPriority, Comparator.nullsLast(Comparator.reverseOrder()));
            case "alpha" -> Comparator.comparing(TodoTask::getTitle, Comparator.nullsLast(Comparator.naturalOrder()));
            case "created" -> Comparator.comparing(TodoTask::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder()));
            case "manual" -> Comparator.comparing(TodoTask::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(TodoTask::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder()));
            default -> smartComparator();
        };
        return tasks.stream().sorted(cmp).toList();
    }

    /** 未完成优先 -> 我的一天/今日到期/逾期 -> 优先级降序 -> 截止日期（空最后）-> 创建时间。 */
    private Comparator<TodoTask> smartComparator() {
        LocalDate today = LocalDate.now();
        return Comparator.comparing(TodoTask::getCompleted)
                .thenComparing(task -> !isMyDayOrDue(task, today))
                .thenComparing(TodoTask::getPriority, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(TodoTask::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(TodoTask::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder()));
    }

    private boolean isMyDayOrDue(TodoTask task, LocalDate today) {
        return (task.getMyDayDate() != null && task.getMyDayDate().equals(today))
                || (task.getDueDate() != null && !task.getDueDate().isAfter(today));
    }

    /** 获取单个任务详情（含步骤与附件数） */
    @Transactional(readOnly = true)
    public TaskDto get(String id) {
        User user = currentUserService.get();
        log.info("获取任务详情 userId={} taskId={}", user.getId(), id);
        TodoTask task = getOwnedTask(id, user.getId());
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getIdInternal()), attachmentCount(task.getIdInternal()));
        log.info("获取任务详情完成 taskId={} title={} completed={}", dto.id(), dto.title(), dto.completed());
        return dto;
    }

    /** 回收站列表：仅 deleted=true 且 purged=false。 */
    @Transactional(readOnly = true)
    public List<TaskDto> listTrash() {
        User user = currentUserService.get();
        List<TaskDto> result = enrich(taskRepository.findByUserExternalIdAndDeletedTrueAndPurgedFalseOrderByUpdateTimeDesc(user.getId()));
        log.info("查询回收站 userId={} 返回 {} 条", user.getId(), result.size());
        return result;
    }

    /** 我的一天“建议”任务 */
    @Transactional(readOnly = true)
    public List<TaskDto> suggestions() {
        User user = currentUserService.get();
        List<TaskDto> result = enrich(taskRepository.findSuggestions(user.getIdInternal(), LocalDate.now()));
        log.info("查询我的一天建议 userId={} 返回 {} 条", user.getId(), result.size());
        return result;
    }

    /** 从回收站恢复（连同其步骤一起恢复）；已彻底清除的任务不可恢复 */
    @Transactional
    public TaskDto restore(String id) {
        User user = currentUserService.get();
        log.info("恢复回收站任务 userId={} taskId={}", user.getId(), id);
        TodoTask task = taskRepository.findByExternalIdAndUserExternalId(id, user.getId())
                .filter(t -> !t.getPurged())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + id));
        task.setDeleted(false);
        task = taskRepository.save(task);
        for (TaskStep s : stepRepository.findByTaskId(task.getIdInternal())) {
            if (s.getDeleted()) {
                s.setDeleted(false);
                stepRepository.save(s);
            }
        }
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getIdInternal()), attachmentCount(task.getIdInternal()));
        log.info("恢复回收站任务完成 taskId={} title={}", dto.id(), dto.title());
        return dto;
    }

    /** 彻底清除（标记清除：任务/步骤/附件记录软删除保留，附件物理文件删除；任务不再出现在回收站且不可恢复） */
    @Transactional
    public void deletePermanent(String id) throws IOException {
        User user = currentUserService.get();
        log.info("彻底清除任务 userId={} taskId={}", user.getId(), id);
        TodoTask task = taskRepository.findByExternalIdAndUserExternalId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + id));
        attachmentService.purgeForTask(task.getIdInternal());
        markStepsDeleted(task.getIdInternal());
        task.setDeleted(true);
        task.setPurged(true);
        taskRepository.save(task);
        log.info("彻底清除任务完成 taskId={} title={} purged=true", task.getId(), task.getTitle());
    }

    // ==================== 创建 / 更新 ====================

    /** 创建任务。req.id() 非空时使用客户端生成的 id；若该 id 已存在则返回 409。 */
    @Transactional
    public TaskDto create(TaskDto.TaskRequest req) {
        User user = currentUserService.get();
        if (req.id() != null && taskRepository.existsByExternalId(req.id())) {
            throw new ConflictException("任务 id 已存在，请改用更新接口: " + req.id());
        }
        String repeatWeekdays = repeatTaskService.normalizeWeekdays(req.repeatWeekdays(), req.repeatType());
        int repeatOccurrence = repeatTaskService.validateAndNormalizeOccurrence(
                req.repeatDayOfMonth(), req.repeatUntil(), req.repeatCount(), req.repeatOccurrence());
        Priority priority = resolvePriority(req.priority(), req.important());
        TodoTask task = TodoTask.builder()
                .externalId(req.id())
                .user(user)
                .list(req.listId() == null ? null : getOwnedList(req.listId(), user.getId()))
                .title(req.title().trim())
                .notes(req.notes())
                .dueDate(DateUtil.parseDate(req.dueDate()))
                .dueTime(DateUtil.parseTime(req.dueTime()))
                .dueEndTime(DateUtil.parseTime(req.dueEndTime()))
                .reminderAt(DateUtil.parseDateTime(req.reminderAt()))
                .important(priority == Priority.HIGH)
                .priority(priority)
                .myDayDate(DateUtil.parseDate(req.myDayDate()))
                .completed(req.purged() && req.completed())
                .completedAt(req.purged() && req.completed() ? LocalDateTime.now(ZoneOffset.UTC) : null)
                .repeatType(parseRepeat(req.repeatType()))
                .repeatInterval(req.repeatInterval() == null || req.repeatInterval() <= 0 ? 1 : req.repeatInterval())
                .repeatWeekdays(repeatWeekdays)
                .repeatDayOfMonth(req.repeatDayOfMonth())
                .repeatUntil(req.repeatUntil())
                .repeatCount(req.repeatCount())
                .repeatOccurrence(repeatOccurrence)
                .sortOrder(req.sortOrder())
                .deleted(req.purged())
                .purged(req.purged())
                .build();
        applyTagIds(task, req.tagIds());
        task = taskRepository.save(task);
        if (req.steps() != null) {
            applySteps(task, req.steps());
        }
        if (req.purged()) {
            markStepsDeleted(task.getIdInternal());
        } else if (req.completed()) {
            task = repeatTaskService.applyCompletion(task, user, true);
        }
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getIdInternal()), attachmentCount(task.getIdInternal()));
        log.info("创建任务完成 id={} title={} listId={} priority={}", dto.id(), dto.title(), dto.listId(), dto.priority());
        return dto;
    }

    /** 全量更新任务（PUT 覆盖语义：未传字段按清除处理；步骤非空时全量替换） */
    @Transactional
    public TaskDto update(String id, TaskDto.TaskRequest req) {
        User user = currentUserService.get();
        log.info("更新任务 userId={} taskId={} title={}", user.getId(), id, req.title());
        TodoTask task = getOwnedTaskForUpdate(id, user.getId());
        String repeatWeekdays = repeatTaskService.normalizeWeekdays(req.repeatWeekdays(), req.repeatType());
        int repeatOccurrence = repeatTaskService.validateAndNormalizeOccurrence(
                req.repeatDayOfMonth(), req.repeatUntil(), req.repeatCount(), req.repeatOccurrence());
        Priority priority = resolvePriority(req.priority(), req.important());
        task.setTitle(req.title().trim());
        task.setNotes(req.notes());
        task.setDueDate(DateUtil.parseDate(req.dueDate()));
        task.setDueTime(DateUtil.parseTime(req.dueTime()));
        task.setDueEndTime(DateUtil.parseTime(req.dueEndTime()));
        task.setReminderAt(DateUtil.parseDateTime(req.reminderAt()));
        task.setImportant(priority == Priority.HIGH);
        task.setPriority(priority);
        task.setMyDayDate(DateUtil.parseDate(req.myDayDate()));
        task.setRepeatType(parseRepeat(req.repeatType()));
        task.setRepeatInterval(req.repeatInterval() == null || req.repeatInterval() <= 0 ? 1 : req.repeatInterval());
        task.setRepeatWeekdays(repeatWeekdays);
        task.setRepeatDayOfMonth(req.repeatDayOfMonth());
        task.setRepeatUntil(req.repeatUntil());
        task.setRepeatCount(req.repeatCount());
        task.setRepeatOccurrence(repeatOccurrence);
        task.setSortOrder(req.sortOrder());
        task.setList(req.listId() == null ? null : getOwnedList(req.listId(), user.getId()));
        applyTagIds(task, req.tagIds());
        if (req.steps() != null) {
            applySteps(task, req.steps());
        }
        if (req.purged()) {
            task.setCompleted(req.completed());
            task.setCompletedAt(req.completed() ? LocalDateTime.now(ZoneOffset.UTC) : null);
            task.setDeleted(true);
            task.setPurged(true);
            task = taskRepository.save(task);
            attachmentService.purgeForTask(task.getIdInternal());
            markStepsDeleted(task.getIdInternal());
        } else {
            task = repeatTaskService.applyCompletion(task, user, req.completed());
        }
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getIdInternal()), attachmentCount(task.getIdInternal()));
        log.info("更新任务完成 taskId={} completed={} priority={}", dto.id(), dto.completed(), dto.priority());
        return dto;
    }

    /** 软删除任务（进回收站，步骤随之软删除，经同步传播） */
    @Transactional
    public void delete(String id) {
        User user = currentUserService.get();
        log.info("删除任务(软删除) userId={} taskId={}", user.getId(), id);
        softDelete(getOwnedTask(id, user.getId()));
        log.info("删除任务完成 taskId={}", id);
    }

    // ==================== 状态与批量操作 ====================

    /** 完成任务；重复任务通过共享服务只生成下一次。 */
    @Transactional
    public TaskDto complete(String id) {
        User user = currentUserService.get();
        log.info("完成任务 userId={} taskId={}", user.getId(), id);
        TodoTask task = repeatTaskService.setCompleted(id, user, true);
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getIdInternal()), attachmentCount(task.getIdInternal()));
        log.info("完成任务完成 taskId={} title={} 重复类型={}", dto.id(), dto.title(), dto.repeatType());
        return dto;
    }

    /** 重开已完成任务（completedAt 清空） */
    @Transactional
    public TaskDto reopen(String id) {
        User user = currentUserService.get();
        log.info("重开任务 userId={} taskId={}", user.getId(), id);
        TodoTask task = repeatTaskService.setCompleted(id, user, false);
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getIdInternal()), attachmentCount(task.getIdInternal()));
        log.info("重开任务完成 taskId={} title={}", dto.id(), dto.title());
        return dto;
    }

    /**
     * 批量操作。只处理当前用户未删除的任务；重复任务完成同样走共享重复服务。
     */
    @Transactional
    public int batch(TaskBatchRequest req) {
        if (req.action() == null) {
            throw new BadRequestException("批量操作类型不能为空");
        }
        if (req.action() == TaskBatchRequest.BatchAction.SET_PRIORITY && req.priority() == null) {
            throw new BadRequestException("SET_PRIORITY 需要 priority 参数");
        }
        User user = currentUserService.get();
        List<String> ids = req.ids() == null ? List.of() : req.ids().stream()
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        List<TodoTask> tasks = ids.isEmpty() ? List.of()
                : taskRepository.findByUserExternalIdAndExternalIdInAndDeletedFalse(user.getId(), ids);
        if (tasks.isEmpty()) {
            return 0;
        }

        TodoList targetList = null;
        if (req.action() == TaskBatchRequest.BatchAction.MOVE && req.listId() != null && !req.listId().isBlank()) {
            targetList = getOwnedList(req.listId(), user.getId());
        }
        List<String> tagIds = normalizeTagIds(req.tagIds());

        switch (req.action()) {
            case COMPLETE -> {
                for (String taskId : tasks.stream().map(TodoTask::getId).sorted().toList()) {
                    repeatTaskService.setCompleted(taskId, user, true);
                }
            }
            case REOPEN -> {
                for (String taskId : tasks.stream().map(TodoTask::getId).sorted().toList()) {
                    repeatTaskService.setCompleted(taskId, user, false);
                }
            }
            case DELETE -> {
                for (TodoTask task : tasks) {
                    softDelete(task);
                }
            }
            case MOVE -> {
                for (TodoTask task : tasks) {
                    task.setList(targetList);
                }
                taskRepository.saveAll(tasks);
            }
            case ADD_TAG -> {
                if (!tagIds.isEmpty()) {
                    List<Tag> owned = tagRepository.findByUserExternalIdAndExternalIdInAndDeletedFalse(user.getId(), tagIds);
                    Set<String> ownedIds = owned.stream().map(Tag::getId).collect(Collectors.toSet());
                    List<String> unknown = tagIds.stream().filter(id -> !ownedIds.contains(id)).toList();
                    if (!unknown.isEmpty()) {
                        throw new NotFoundException("标签不存在: " + String.join(",", unknown));
                    }
                    for (TodoTask task : tasks) {
                        LinkedHashSet<Long> merged = new LinkedHashSet<>(task.getTagIds());
                        merged.addAll(owned.stream().map(Tag::getIdInternal).toList());
                        task.setTagIds(new ArrayList<>(merged));
                    }
                    taskRepository.saveAll(tasks);
                }
            }
            case REMOVE_TAG -> {
                if (!tagIds.isEmpty()) {
                    for (TodoTask task : tasks) {
                        task.setTagIds(new ArrayList<>(task.getTagIds().stream()
                                .filter(id -> !ownedInternalTagIds(task, tagIds).contains(id))
                                .toList()));
                    }
                    taskRepository.saveAll(tasks);
                }
            }
            case SET_PRIORITY -> {
                for (TodoTask task : tasks) {
                    task.setPriority(req.priority());
                    task.setImportant(req.priority() == Priority.HIGH);
                }
                taskRepository.saveAll(tasks);
            }
        }
        log.info("任务批量操作完成 userId={} action={} 实际更新 {} 条", user.getId(), req.action(), tasks.size());
        return tasks.size();
    }

    /** 加入我的一天；date 为空取今天 */
    @Transactional
    public TaskDto addToMyDay(String id, String date) {
        User user = currentUserService.get();
        log.info("加入我的一天 userId={} taskId={} date={}", user.getId(), id, date);
        TodoTask task = getOwnedTask(id, user.getId());
        task.setMyDayDate(DateUtil.parseDate(date) == null ? LocalDate.now() : DateUtil.parseDate(date));
        task = taskRepository.save(task);
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getIdInternal()), attachmentCount(task.getIdInternal()));
        log.info("加入我的一天完成 taskId={} myDayDate={}", dto.id(), dto.myDayDate());
        return dto;
    }

    /** 移出我的一天（myDayDate 置空） */
    @Transactional
    public TaskDto removeFromMyDay(String id) {
        User user = currentUserService.get();
        log.info("移出我的一天 userId={} taskId={}", user.getId(), id);
        TodoTask task = getOwnedTask(id, user.getId());
        task.setMyDayDate(null);
        task = taskRepository.save(task);
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getIdInternal()), attachmentCount(task.getIdInternal()));
        log.info("移出我的一天完成 taskId={}", dto.id());
        return dto;
    }

    /** 清空已完成（软删除，同步传播） */
    @Transactional
    public int deleteCompleted() {
        User user = currentUserService.get();
        List<TodoTask> done = taskRepository.findCompletedForUser(user.getId());
        for (TodoTask t : done) {
            t.setDeleted(true);
        }
        taskRepository.saveAll(done);
        for (TodoTask task : done) {
            markStepsDeleted(task.getIdInternal());
        }
        log.info("清空已完成 userId={} 软删除 {} 条", user.getId(), done.size());
        return done.size();
    }

    /** 手动排序：严格按传入 id 顺序写 sortOrder，忽略重复、非本人及不存在 id。 */
    @Transactional
    public int reorder(List<String> ids) {
        User user = currentUserService.get();
        log.info("任务手动排序 userId={} 传入 {} 个 id", user.getId(), ids == null ? 0 : ids.size());
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        int order = 1;
        Set<String> seen = new HashSet<>();
        for (String id : ids) {
            if (id == null || id.isBlank() || !seen.add(id)) {
                continue;
            }
            TodoTask task = taskRepository.findByExternalIdAndUserExternalId(id, user.getId())
                    .filter(t -> !t.getDeleted())
                    .orElse(null);
            if (task != null) {
                task.setSortOrder(order * 10.0);
                taskRepository.save(task);
                order++;
            }
        }
        int count = order - 1;
        log.info("任务手动排序完成 实际更新 {} 条", count);
        return count;
    }

    // ==================== 内部方法 ====================

    private void softDelete(TodoTask task) {
        task.setDeleted(true);
        taskRepository.save(task);
        markStepsDeleted(task.getIdInternal());
    }

    private void markStepsDeleted(Long taskId) {
        for (TaskStep step : stepRepository.findByTaskIdAndDeletedFalseOrderBySortOrderAscCreateTimeAsc(taskId)) {
            step.setDeleted(true);
            stepRepository.save(step);
        }
    }

    /**
     * 应用任务的标签引用（全量替换语义）。
     * tagIds 为 null 表示本次不修改标签；非 null 时按传入列表全量替换。
     */
    private void applyTagIds(TodoTask task, List<String> tagIds) {
        if (tagIds == null) {
            return;
        }
        User user = currentUserService.get();
        List<String> ids = normalizeTagIds(tagIds);
        if (ids.isEmpty()) {
            task.setTagIds(new ArrayList<>());
            return;
        }
        List<Tag> owned = tagRepository.findByUserExternalIdAndExternalIdIn(user.getId(), ids);
        Set<String> ownedIds = owned.stream().map(Tag::getId).collect(Collectors.toSet());
        List<String> unknown = ids.stream().filter(id -> !ownedIds.contains(id)).toList();
        if (!unknown.isEmpty()) {
            throw new NotFoundException("标签不存在: " + String.join(",", unknown));
        }
        task.setTagIds(new ArrayList<>(owned.stream().map(Tag::getIdInternal).toList()));
    }

    private List<Long> ownedInternalTagIds(TodoTask task, List<String> externalIds) {
        return tagRepository.findByUserExternalIdAndExternalIdIn(task.getUser().getId(), externalIds).stream().map(Tag::getIdInternal).toList();
    }

    private List<String> normalizeTagIds(List<String> tagIds) {
        if (tagIds == null) {
            return List.of();
        }
        return tagIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    /** 步骤全量替换：更新已有、创建新增、软删除缺失 */
    private void applySteps(TodoTask task, List<StepDto.StepRequest> requests) {
        List<TaskStep> existing = stepRepository.findByTaskIdAndDeletedFalseOrderBySortOrderAscCreateTimeAsc(task.getIdInternal());
        Map<String, TaskStep> byId = new HashMap<>();
        for (TaskStep s : existing) {
            byId.put(s.getId(), s);
        }
        Set<String> incomingIds = new HashSet<>();
        for (StepDto.StepRequest r : requests) {
            if (r.id() != null && stepRepository.existsByExternalId(r.id()) && !byId.containsKey(r.id())) {
                throw new ConflictException("步骤 id 属于其他任务: " + r.id());
            }
            TaskStep step = r.id() == null ? null : byId.get(r.id());
            if (step != null) {
                step.setTitle(r.title().trim());
                step.setCompleted(r.completed());
                if (r.sortOrder() != null) {
                    step.setSortOrder(r.sortOrder());
                }
                stepRepository.save(step);
                incomingIds.add(step.getId());
            } else {
                TaskStep created = stepRepository.save(TaskStep.builder()
                        .externalId(r.id())
                        .task(task)
                        .title(r.title().trim())
                        .completed(r.completed())
                        .sortOrder(r.sortOrder())
                        .deleted(false)
                        .build());
                incomingIds.add(created.getId());
            }
        }
        for (TaskStep s : existing) {
            if (!incomingIds.contains(s.getId())) {
                s.setDeleted(true);
                stepRepository.save(s);
            }
        }
    }

    /** 任务的可见步骤列表（排序权重正序） */
    private List<TaskStep> stepsOf(Long taskId) {
        return stepRepository.findByTaskIdAndDeletedFalseOrderBySortOrderAscCreateTimeAsc(taskId);
    }

    /** 任务的可见附件数量 */
    private int attachmentCount(Long taskId) {
        return attachmentRepository.findByTaskIdAndDeletedFalseOrderByCreateTimeAsc(taskId).size();
    }

    /** 批量装载步骤与附件数，避免 N+1 序列化问题 */
    private List<TaskDto> enrich(List<TodoTask> tasks) {
        if (tasks.isEmpty()) {
            return List.of();
        }
        List<Long> ids = tasks.stream().map(TodoTask::getIdInternal).toList();
        Map<Long, List<TaskStep>> stepsByTask = new HashMap<>();
        for (TaskStep s : stepRepository.findByTaskIdInAndDeletedFalse(ids)) {
            stepsByTask.computeIfAbsent(s.getTask().getIdInternal(), k -> new ArrayList<>()).add(s);
        }
        Map<Long, Integer> attachCount = new HashMap<>();
        for (Attachment a : attachmentRepository.findByTaskIdInAndDeletedFalse(ids)) {
            attachCount.merge(a.getTask().getIdInternal(), 1, Integer::sum);
        }
        Map<Long, List<Long>> tagIdsByTask = tagIdsByTask(ids);
        return tasks.stream()
                .map(t -> mapper.toDto(t, tagIdsByTask.getOrDefault(t.getIdInternal(), List.of()),
                        stepsByTask.getOrDefault(t.getIdInternal(), List.of()),
                        attachCount.getOrDefault(t.getIdInternal(), 0)))
                .toList();
    }

    /** 批量装载任务→标签引用映射（一次查询取回所有任务的标签，避免逐个懒加载） */
    private Map<Long, List<Long>> tagIdsByTask(List<Long> taskIds) {
        Map<Long, List<Long>> map = new HashMap<>();
        for (Object[] row : taskRepository.findTagIdsByTaskIds(taskIds)) {
            map.computeIfAbsent(((Number) row[0]).longValue(), k -> new ArrayList<>()).add(((Number) row[1]).longValue());
        }
        return map;
    }

    /** 按用户查找未删除清单，不存在抛 404 */
    private TodoList getOwnedList(String listId, String userId) {
        return listRepository.findByExternalIdAndUserExternalId(listId, userId)
                .filter(list -> !list.getDeleted())
                .orElseThrow(() -> new NotFoundException("清单不存在: " + listId));
    }

    /** 按用户查找未删除且未彻底清除的任务，不存在抛 404 */
    private TodoTask getOwnedTask(String id, String userId) {
        return taskRepository.findByExternalIdAndUserExternalId(id, userId)
                .filter(t -> !t.getDeleted() && !t.getPurged())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + id));
    }

    /** PUT 全量更新前锁住任务行，保证更新与完成态转换不会被并发完成穿透。 */
    private TodoTask getOwnedTaskForUpdate(String id, String userId) {
        return taskRepository.findByExternalIdForUpdate(id)
                .filter(t -> t.getUser().getId().equals(userId) && !t.getDeleted() && !t.getPurged())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + id));
    }

    /** priority 优先；未提供时兼容旧 important=true -> HIGH。 */
    private Priority resolvePriority(Priority priority, Boolean important) {
        if (priority != null) {
            return priority;
        }
        return Boolean.TRUE.equals(important) ? Priority.HIGH : Priority.NONE;
    }

    /** 解析重复类型字符串；空白视为 NONE，非法值抛 400 */
    private RepeatType parseRepeat(String value) {
        if (value == null || value.isBlank()) {
            return RepeatType.NONE;
        }
        if ("WEEKDAYS".equalsIgnoreCase(value.trim())) {
            return RepeatType.DAILY;
        }
        try {
            return RepeatType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("不支持的重复类型: " + value + "（可选 NONE/DAILY/WEEKLY/MONTHLY/YEARLY；WEEKDAYS 映射为 DAILY+1..5）");
        }
    }

    /** 空白串归一化为 null（关键字等可选参数） */
    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** LIKE 通配符按字面转义，查询中使用 ! 作为 escape 字符。 */
    private String escapeLike(String value) {
        if (value == null) {
            return null;
        }
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    /** 快速添加智能语法解析（语法见 SmartParseUtil） */
    public SmartParseUtil.ParsedTask parseSmart(String text) {
        return SmartParseUtil.parse(text);
    }
}
