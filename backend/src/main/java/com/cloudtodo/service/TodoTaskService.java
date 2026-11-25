package com.cloudtodo.service;

import com.cloudtodo.dto.ListDto;
import com.cloudtodo.dto.StepDto;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.entity.Attachment;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 任务服务：微软 To Do 核心能力
 * - 智能视图：我的一天 / 重要 / 已计划 / 全部 / 已完成 / 指定清单 / 搜索
 * - 截止日期、提醒、星标、我的一天、重复规则（完成后自动生成下一次）
 * - 步骤子清单（全量替换语义）
 * - 软删除（同步传播）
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

    // ==================== 查询 ====================

    /**
     * 智能视图查询（默认 smart 排序）。
     *
     * @param listId       指定清单 id，null 查全部清单
     * @param tagId        指定标签 id，null 查全部标签
     * @param importantOnly 仅看重要（星标）
     * @param myDayOnly    仅看我的一天
     * @param plannedOnly  仅看已计划（有截止日期）
     * @param completed    完成状态过滤，null 不过滤
     * @param keyword      标题关键字，null/空白不过滤
     */
    @Transactional(readOnly = true)
    public List<TaskDto> findForView(String listId, String tagId, boolean importantOnly, boolean myDayOnly,
                                     boolean plannedOnly, Boolean completed, String keyword) {
        User user = currentUserService.get();
        log.info("查询任务视图 userId={} listId={} tagId={} importantOnly={} myDayOnly={} plannedOnly={} completed={} keyword={}",
                user.getId(), listId, tagId, importantOnly, myDayOnly, plannedOnly, completed, keyword);
        List<TodoTask> tasks = taskRepository.findForView(user.getId(), listId, tagId, importantOnly, myDayOnly,
                plannedOnly, completed, LocalDate.now(), blankToNull(keyword));
        List<TaskDto> result = enrich(tasks);
        log.info("查询任务视图完成 userId={} 返回 {} 条", user.getId(), result.size());
        return result;
    }

    /**
     * 智能视图查询（支持自定义排序）。
     *
     * @param sort smart(默认) | due | importance | alpha | created | manual
     */
    @Transactional(readOnly = true)
    public List<TaskDto> findForView(String listId, String tagId, boolean importantOnly, boolean myDayOnly,
                                     boolean plannedOnly, Boolean completed, String keyword,
                                     String sort) {
        User user = currentUserService.get();
        log.info("查询任务视图 userId={} listId={} tagId={} importantOnly={} myDayOnly={} plannedOnly={} completed={} keyword={} sort={}",
                user.getId(), listId, tagId, importantOnly, myDayOnly, plannedOnly, completed, keyword, sort);
        List<TodoTask> tasks = taskRepository.findForView(user.getId(), listId, tagId, importantOnly, myDayOnly,
                plannedOnly, completed, LocalDate.now(), blankToNull(keyword));
        List<TaskDto> result = enrich(applySort(tasks, sort));
        log.info("查询任务视图完成 userId={} sort={} 返回 {} 条", user.getId(), sort, result.size());
        return result;
    }

    /**
     * 按视图名查询任务（Web Controller 与 MCP 工具共用，避免两处视图映射漂移）。
     *
     * @param view      myday=我的一天, important=重要, planned=已计划, all=所有,
     *                  completed=已完成, trash=回收站（回收站忽略 completed/q/sort 之外的过滤）,
     *                  calendar=日历区间（需 from/to，YYYY-MM-DD，含已完成）
     * @param listId    指定清单（优先于 view）
     * @param tagId     指定标签（与 listId 可同时生效）
     * @param q         标题关键字搜索
     * @param completed 覆盖完成状态过滤（默认 false；view=completed 时为 true）
     * @param sort      smart(默认) | due | importance | alpha | created | manual
     * @param from/to   view=calendar 时的日期区间（闭区间）
     */
    @Transactional(readOnly = true)
    public List<TaskDto> listByView(String view, String listId, String tagId, String q, Boolean completed, String sort,
                                    String from, String to) {
        if ("trash".equalsIgnoreCase(view)) {
            return listTrash();
        }
        if ("calendar".equalsIgnoreCase(view)) {
            return findForCalendar(from, to, sort);
        }
        boolean importantOnly = "important".equalsIgnoreCase(view);
        boolean myDayOnly = "myday".equalsIgnoreCase(view) || "my-day".equalsIgnoreCase(view);
        boolean plannedOnly = "planned".equalsIgnoreCase(view);
        Boolean completedFilter = completed != null
                ? completed
                : ("completed".equalsIgnoreCase(view) ? Boolean.TRUE : Boolean.FALSE);
        return findForView(listId, tagId, importantOnly, myDayOnly, plannedOnly, completedFilter, q, sort);
    }

    /** 日历视图：截止日期落在 [from, to] 区间内的任务（含已完成，前端按完成状态过滤展示） */
    @Transactional(readOnly = true)
    public List<TaskDto> findForCalendar(String from, String to, String sort) {
        User user = currentUserService.get();
        LocalDate start = DateUtil.parseDate(from);
        LocalDate end = DateUtil.parseDate(to);
        if (start == null || end == null) {
            throw new BadRequestException("日历视图需要 from/to 参数（格式 YYYY-MM-DD）");
        }
        if (start.isAfter(end)) {
            throw new BadRequestException("日历区间起止颠倒: " + from + " > " + to);
        }
        List<TodoTask> tasks = taskRepository.findByUserIdAndDeletedFalseAndDueDateBetweenOrderByDueDateAscDueTimeAscCreatedAtAsc(
                user.getId(), start, end);
        return enrich(applySort(tasks, sort));
    }

    /** 排序选项：smart(默认智能排序) / due / importance / alpha / created / manual */
    private List<TodoTask> applySort(List<TodoTask> tasks, String sort) {
        if (sort == null || sort.isBlank() || "smart".equalsIgnoreCase(sort)) {
            return tasks;
        }
        Comparator<TodoTask> cmp = switch (sort.toLowerCase()) {
            case "due" -> Comparator.comparing(TodoTask::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()));
            case "importance" -> Comparator.comparing(TodoTask::isImportant).reversed();
            case "alpha" -> Comparator.comparing(TodoTask::getTitle, Comparator.nullsLast(Comparator.naturalOrder()));
            case "created" -> Comparator.comparing(TodoTask::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
            case "manual" -> Comparator.comparing(TodoTask::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()));
            default -> null;
        };
        if (cmp == null) return tasks;
        return tasks.stream().sorted(cmp).toList();
    }

    /** 获取单个任务详情（含步骤与附件数） */
    @Transactional(readOnly = true)
    public TaskDto get(String id) {
        User user = currentUserService.get();
        log.info("获取任务详情 userId={} taskId={}", user.getId(), id);
        TodoTask task = getOwnedTask(id, user.getId());
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(id), attachmentCount(id));
        log.info("获取任务详情完成 taskId={} title={} completed={}", dto.id(), dto.title(), dto.completed());
        return dto;
    }

    /** 回收站列表 */
    @Transactional(readOnly = true)
    public List<TaskDto> listTrash() {
        User user = currentUserService.get();
        List<TaskDto> result = enrich(taskRepository.findByUserIdAndDeletedTrueAndPurgedFalseOrderByUpdatedAtDesc(user.getId()));
        log.info("查询回收站 userId={} 返回 {} 条", user.getId(), result.size());
        return result;
    }

    /** 我的一天“建议”任务 */
    @Transactional(readOnly = true)
    public List<TaskDto> suggestions() {
        User user = currentUserService.get();
        List<TaskDto> result = enrich(taskRepository.findSuggestions(user.getId(), LocalDate.now()));
        log.info("查询我的一天建议 userId={} 返回 {} 条", user.getId(), result.size());
        return result;
    }

    /** 从回收站恢复（连同其步骤一起恢复）；已彻底清除的任务不可恢复 */
    @Transactional
    public TaskDto restore(String id) {
        User user = currentUserService.get();
        log.info("恢复回收站任务 userId={} taskId={}", user.getId(), id);
        TodoTask task = taskRepository.findByIdAndUserId(id, user.getId())
                .filter(t -> !t.isPurged())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + id));
        task.setDeleted(false);
        task = taskRepository.save(task);
        for (TaskStep s : stepRepository.findByTaskId(task.getId())) {
            if (s.isDeleted()) {
                s.setDeleted(false);
                stepRepository.save(s);
            }
        }
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getId()), attachmentCount(task.getId()));
        log.info("恢复回收站任务完成 taskId={} title={}", dto.id(), dto.title());
        return dto;
    }

    /** 彻底清除（标记清除：任务/步骤/附件记录软删除保留，附件物理文件删除；任务不再出现在回收站且不可恢复） */
    @Transactional
    public void deletePermanent(String id) throws IOException {
        User user = currentUserService.get();
        log.info("彻底清除任务 userId={} taskId={}", user.getId(), id);
        TodoTask task = taskRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + id));
        attachmentService.purgeForTask(task.getId());
        for (TaskStep s : stepRepository.findByTaskId(task.getId())) {
            s.setDeleted(true);
            stepRepository.save(s);
        }
        task.setDeleted(true);
        task.setPurged(true);
        taskRepository.save(task);
        log.info("彻底清除任务完成 taskId={} title={} purged=true", task.getId(), task.getTitle());
    }

    // ==================== 创建 / 更新 ====================

    /**
     * 创建任务。req.id() 非空时使用客户端生成的 id（离线创建后同步的场景）；
     * 若该 id 已存在则返回 409。
     */
    @Transactional
    public TaskDto create(TaskDto.TaskRequest req) {
        User user = currentUserService.get();
        if (req.id() != null && taskRepository.existsById(req.id())) {
            throw new ConflictException("任务 id 已存在，请改用更新接口: " + req.id());
        }
        TodoTask task = TodoTask.builder()
                .id(req.id())
                .user(user)
                .list(req.listId() == null ? null : getOwnedList(req.listId(), user.getId()))
                .title(req.title().trim())
                .notes(req.notes())
                .dueDate(DateUtil.parseDate(req.dueDate()))
                .dueTime(DateUtil.parseTime(req.dueTime()))
                .dueEndTime(DateUtil.parseTime(req.dueEndTime()))
                .reminderAt(DateUtil.parseDateTime(req.reminderAt()))
                .important(req.important())
                .myDayDate(DateUtil.parseDate(req.myDayDate()))
                .completed(req.completed())
                .completedAt(req.completed() ? Instant.now() : null)
                .repeatType(parseRepeat(req.repeatType()))
                .repeatInterval(req.repeatInterval() == null || req.repeatInterval() <= 0 ? 1 : req.repeatInterval())
                .sortOrder(req.sortOrder())
                .deleted(false)
                .build();
        applyTagIds(task, req.tagIds());
        task = taskRepository.save(task);
        if (req.steps() != null) {
            applySteps(task, req.steps());
        }
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getId()), attachmentCount(task.getId()));
        log.info("创建任务完成 id={} title={} listId={}", dto.id(), dto.title(), dto.listId());
        return dto;
    }

    /** 全量更新任务（PUT 覆盖语义：未传字段按清除处理；步骤非空时全量替换） */
    @Transactional
    public TaskDto update(String id, TaskDto.TaskRequest req) {
        User user = currentUserService.get();
        log.info("更新任务 userId={} taskId={} title={}", user.getId(), id, req.title());
        TodoTask task = getOwnedTask(id, user.getId());
        task.setTitle(req.title().trim());
        task.setNotes(req.notes());
        task.setDueDate(DateUtil.parseDate(req.dueDate()));
        task.setDueTime(DateUtil.parseTime(req.dueTime()));
        task.setDueEndTime(DateUtil.parseTime(req.dueEndTime()));
        task.setReminderAt(DateUtil.parseDateTime(req.reminderAt()));
        task.setImportant(req.important());
        task.setMyDayDate(DateUtil.parseDate(req.myDayDate()));
        task.setRepeatType(parseRepeat(req.repeatType()));
        task.setRepeatInterval(req.repeatInterval() == null || req.repeatInterval() <= 0 ? 1 : req.repeatInterval());
        task.setSortOrder(req.sortOrder());
        task.setList(req.listId() == null ? null : getOwnedList(req.listId(), user.getId()));
        applyTagIds(task, req.tagIds());
        if (task.isCompleted() != req.completed()) {
            task.setCompleted(req.completed());
            task.setCompletedAt(req.completed() ? Instant.now() : null);
        }
        if (req.steps() != null) {
            applySteps(task, req.steps());
        }
        task = taskRepository.save(task);
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getId()), attachmentCount(task.getId()));
        log.info("更新任务完成 taskId={} completed={}", dto.id(), dto.completed());
        return dto;
    }

    /** 软删除任务（进回收站，步骤随之软删除，经同步传播） */
    @Transactional
    public void delete(String id) {
        User user = currentUserService.get();
        log.info("删除任务(软删除) userId={} taskId={}", user.getId(), id);
        TodoTask task = getOwnedTask(id, user.getId());
        task.setDeleted(true);
        taskRepository.save(task);
        for (TaskStep s : stepRepository.findByTaskIdAndDeletedFalseOrderBySortOrderAscCreatedAtAsc(task.getId())) {
            s.setDeleted(true);
            stepRepository.save(s);
        }
        log.info("删除任务完成 taskId={} title={}", task.getId(), task.getTitle());
    }

    // ==================== 状态操作 ====================

    /** 完成任务；若设置了重复规则，自动生成下一次任务 */
    @Transactional
    public TaskDto complete(String id) {
        User user = currentUserService.get();
        log.info("完成任务 userId={} taskId={}", user.getId(), id);
        TodoTask task = getOwnedTask(id, user.getId());
        if (!task.isCompleted()) {
            task.setCompleted(true);
            task.setCompletedAt(Instant.now());
            task = taskRepository.save(task);
            if (task.getRepeatType() != null && task.getRepeatType() != RepeatType.NONE) {
                spawnNextOccurrence(task, user);
            }
        }
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getId()), attachmentCount(task.getId()));
        log.info("完成任务完成 taskId={} title={} 重复类型={}", dto.id(), dto.title(), dto.repeatType());
        return dto;
    }

    /** 重开已完成任务（completedAt 清空） */
    @Transactional
    public TaskDto reopen(String id) {
        User user = currentUserService.get();
        log.info("重开任务 userId={} taskId={}", user.getId(), id);
        TodoTask task = getOwnedTask(id, user.getId());
        task.setCompleted(false);
        task.setCompletedAt(null);
        task = taskRepository.save(task);
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getId()), attachmentCount(task.getId()));
        log.info("重开任务完成 taskId={} title={}", dto.id(), dto.title());
        return dto;
    }

    /** 加入“我的一天”；date 为空取今天 */
    @Transactional
    public TaskDto addToMyDay(String id, String date) {
        User user = currentUserService.get();
        log.info("加入我的一天 userId={} taskId={} date={}", user.getId(), id, date);
        TodoTask task = getOwnedTask(id, user.getId());
        task.setMyDayDate(DateUtil.parseDate(date) == null ? LocalDate.now() : DateUtil.parseDate(date));
        task = taskRepository.save(task);
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getId()), attachmentCount(task.getId()));
        log.info("加入我的一天完成 taskId={} myDayDate={}", dto.id(), dto.myDayDate());
        return dto;
    }

    /** 移出“我的一天”（myDayDate 置空） */
    @Transactional
    public TaskDto removeFromMyDay(String id) {
        User user = currentUserService.get();
        log.info("移出我的一天 userId={} taskId={}", user.getId(), id);
        TodoTask task = getOwnedTask(id, user.getId());
        task.setMyDayDate(null);
        task = taskRepository.save(task);
        TaskDto dto = mapper.toDto(task, task.getTagIds(), stepsOf(task.getId()), attachmentCount(task.getId()));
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
        log.info("清空已完成 userId={} 软删除 {} 条", user.getId(), done.size());
        return done.size();
    }

    /** 手动排序：按传入 id 顺序重排 sortOrder 权重 */
    @Transactional
    public void reorder(List<String> ids) {
        User user = currentUserService.get();
        log.info("任务手动排序 userId={} 传入 {} 个 id", user.getId(), ids == null ? 0 : ids.size());
        List<TodoTask> tasks = taskRepository.findAllById(ids).stream()
                .filter(t -> t.getUser().getId().equals(user.getId()))
                .toList();
        for (int i = 0; i < tasks.size(); i++) {
            tasks.get(i).setSortOrder((i + 1) * 10.0);
        }
        taskRepository.saveAll(tasks);
        log.info("任务手动排序完成 实际更新 {} 条", tasks.size());
    }

    // ==================== 内部方法 ====================

    /** 完成重复任务时生成下一次任务（复制标题/备注/清单/星标/步骤，步骤重置为未完成） */
    private void spawnNextOccurrence(TodoTask task, User user) {
        LocalDate baseDue = task.getDueDate() != null ? task.getDueDate() : LocalDate.now();
        LocalDate nextDue = mapper.nextDueDate(baseDue, task.getRepeatType(), task.getRepeatInterval());
        if (nextDue == null) {
            return;
        }
        TodoTask next = TodoTask.builder()
                .user(user)
                .list(task.getList())
                .title(task.getTitle())
                .notes(task.getNotes())
                .dueDate(nextDue)
                .dueTime(task.getDueTime())
                .dueEndTime(task.getDueEndTime())
                .reminderAt(mapper.shiftReminder(task.getReminderAt(), baseDue, nextDue))
                .important(task.isImportant())
                .repeatType(task.getRepeatType())
                .repeatInterval(task.getRepeatInterval())
                .sortOrder(task.getSortOrder())
                .tagIds(new ArrayList<>(task.getTagIds()))
                .deleted(false)
                .build();
        next = taskRepository.save(next);
        List<TaskStep> steps = stepRepository.findByTaskIdAndDeletedFalseOrderBySortOrderAscCreatedAtAsc(task.getId());
        for (TaskStep s : steps) {
            stepRepository.save(TaskStep.builder()
                    .task(next)
                    .title(s.getTitle())
                    .completed(false)
                    .sortOrder(s.getSortOrder())
                    .deleted(false)
                    .build());
        }
    }

    /**
     * 应用任务的标签引用（全量替换语义）。
     *
     * <p>tagIds 为 null 表示本次不修改标签（与 steps 的处理方式一致）；
     * 非 null 时按传入列表全量替换。标签必须属于当前用户，
     * 引用不存在的标签抛 404，避免产生悬空引用。
     */
    private void applyTagIds(TodoTask task, List<String> tagIds) {
        if (tagIds == null) {
            return;
        }
        User user = currentUserService.get();
        List<String> ids = tagIds.stream().filter(id -> id != null && !id.isBlank()).distinct().toList();
        if (ids.isEmpty()) {
            task.setTagIds(new ArrayList<>());
            return;
        }
        List<Tag> owned = tagRepository.findByUserIdAndIdIn(user.getId(), ids);
        Set<String> ownedIds = owned.stream().map(Tag::getId).collect(Collectors.toSet());
        List<String> unknown = ids.stream().filter(id -> !ownedIds.contains(id)).toList();
        if (!unknown.isEmpty()) {
            throw new NotFoundException("标签不存在: " + String.join(",", unknown));
        }
        task.setTagIds(new ArrayList<>(ids));
    }

    /** 步骤全量替换：更新已有、创建新增、软删除缺失 */    private void applySteps(TodoTask task, List<StepDto.StepRequest> requests) {
        List<TaskStep> existing = stepRepository.findByTaskIdAndDeletedFalseOrderBySortOrderAscCreatedAtAsc(task.getId());
        Map<String, TaskStep> byId = new HashMap<>();
        for (TaskStep s : existing) {
            byId.put(s.getId(), s);
        }
        Set<String> incomingIds = new HashSet<>();
        for (StepDto.StepRequest r : requests) {
            if (r.id() != null && stepRepository.existsById(r.id()) && !byId.containsKey(r.id())) {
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
                        .id(r.id())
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
    private List<TaskStep> stepsOf(String taskId) {
        return stepRepository.findByTaskIdAndDeletedFalseOrderBySortOrderAscCreatedAtAsc(taskId);
    }

    /** 任务的可见附件数量 */
    private int attachmentCount(String taskId) {
        return attachmentRepository.findByTaskIdAndDeletedFalseOrderByCreatedAtAsc(taskId).size();
    }

    /** 批量装载步骤与附件数，避免 N+1 序列化问题 */
    private List<TaskDto> enrich(List<TodoTask> tasks) {
        if (tasks.isEmpty()) {
            return List.of();
        }
        List<String> ids = tasks.stream().map(TodoTask::getId).toList();
        Map<String, List<TaskStep>> stepsByTask = new HashMap<>();
        for (TaskStep s : stepRepository.findByTaskIdInAndDeletedFalse(ids)) {
            stepsByTask.computeIfAbsent(s.getTask().getId(), k -> new ArrayList<>()).add(s);
        }
        Map<String, Integer> attachCount = new HashMap<>();
        for (Attachment a : attachmentRepository.findByTaskIdInAndDeletedFalse(ids)) {
            attachCount.merge(a.getTask().getId(), 1, Integer::sum);
        }
        Map<String, List<String>> tagIdsByTask = tagIdsByTask(ids);
        return tasks.stream()
                .map(t -> mapper.toDto(t, tagIdsByTask.getOrDefault(t.getId(), List.of()),
                        stepsByTask.getOrDefault(t.getId(), List.of()),
                        attachCount.getOrDefault(t.getId(), 0)))
                .toList();
    }

    /** 批量装载任务→标签引用映射（一次查询取回所有任务的标签，避免逐个任务懒加载） */
    private Map<String, List<String>> tagIdsByTask(List<String> taskIds) {
        Map<String, List<String>> map = new HashMap<>();
        for (Object[] row : taskRepository.findTagIdsByTaskIds(taskIds)) {
            map.computeIfAbsent((String) row[0], k -> new ArrayList<>()).add((String) row[1]);
        }
        return map;
    }

    /** 按用户查找清单，不存在抛 404（创建/更新任务时校验归属） */
    private TodoList getOwnedList(String listId, String userId) {
        return listRepository.findByIdAndUserId(listId, userId)
                .orElseThrow(() -> new NotFoundException("清单不存在: " + listId));
    }

    /** 按用户查找未删除的任务，不存在或已删除抛 404 */
    private TodoTask getOwnedTask(String id, String userId) {
        return taskRepository.findByIdAndUserId(id, userId)
                .filter(t -> !t.isDeleted())
                .orElseThrow(() -> new NotFoundException("任务不存在: " + id));
    }

    /** 解析重复类型字符串；空白视为 NONE，非法值抛 400 */
    private RepeatType parseRepeat(String value) {
        if (value == null || value.isBlank()) {
            return RepeatType.NONE;
        }
        try {
            return RepeatType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("不支持的重复类型: " + value + "（可选 NONE/DAILY/WEEKLY/MONTHLY/YEARLY）");
        }
    }

    /** 空白串归一化为 null（关键字等可选参数） */
    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** 快速添加智能语法解析（语法见 SmartParseUtil） */
    public SmartParseUtil.ParsedTask parseSmart(String text) {
        return SmartParseUtil.parse(text);
    }
}
