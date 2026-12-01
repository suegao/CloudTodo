package com.cloudtodo.service;

import com.cloudtodo.dto.AttachmentDto;
import com.cloudtodo.dto.FolderDto;
import com.cloudtodo.dto.ListDto;
import com.cloudtodo.dto.StepDto;
import com.cloudtodo.dto.SyncDtos;
import com.cloudtodo.dto.TagDto;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.entity.Attachment;
import com.cloudtodo.entity.Folder;
import com.cloudtodo.entity.Priority;
import com.cloudtodo.entity.RepeatType;
import com.cloudtodo.entity.Tag;
import com.cloudtodo.entity.TaskStep;
import com.cloudtodo.entity.TodoList;
import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.entity.User;
import com.cloudtodo.repository.AttachmentRepository;
import com.cloudtodo.repository.FolderRepository;
import com.cloudtodo.repository.TagRepository;
import com.cloudtodo.repository.TaskStepRepository;
import com.cloudtodo.repository.TodoListRepository;
import com.cloudtodo.repository.TodoTaskRepository;
import com.cloudtodo.util.CurrentUserService;
import com.cloudtodo.util.DateUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 多端同步服务。
 *
 * pull: GET /api/sync/changes?since=<ISO8601>，返回该时刻之后的所有变更（含软删除），
 *       客户端以 updatedAt 作为水位线；首次同步传 since=epoch 全量拉取。
 * push: POST /api/sync/push，客户端批量上报本地变更（客户端生成 UUID 主键），
 *       服务端按 updatedAt 做最后写入优先(LWW)：服务端版本更新时返回 conflicts，
 *       客户端重新拉取合并。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SyncService {

    private final TodoListRepository listRepository;
    private final FolderRepository folderRepository;
    private final TagRepository tagRepository;
    private final TodoTaskRepository taskRepository;
    private final TaskStepRepository stepRepository;
    private final AttachmentRepository attachmentRepository;
    private final AttachmentService attachmentService;
    private final CurrentUserService currentUserService;
    private final TaskMapper mapper;
    private final RepeatTaskService repeatTaskService;
    private final FolderService folderService;
    private final TodoListService listService;

    /**
     * 增量拉取：返回当前用户 updatedAt 晚于 since 的全部变更（含软删除），
     * 任务内联全量步骤；响应 serverTime 为下次 pull 的水位线。
     */
    @Transactional(readOnly = true)
    public SyncDtos.SyncChangesResponse pull(String sinceParam) {
        User user = currentUserService.get();
        Instant since = DateUtil.parseSince(sinceParam);
        log.info("同步 pull 开始 userId={} since={}", user.getId(), since);

        List<TodoList> lists = listRepository.findByUserIdAndUpdatedAtAfter(user.getId(), since);
        List<Folder> folders = folderRepository.findByUserIdAndUpdatedAtAfter(user.getId(), since);
        List<Tag> tags = tagRepository.findByUserIdAndUpdatedAtAfter(user.getId(), since);
        List<TodoTask> tasks = taskRepository.findByUserIdAndUpdatedAtAfter(user.getId(), since);
        List<TaskStep> steps = stepRepository.findByTaskUserIdAndUpdatedAtAfter(user.getId(), since);
        List<Attachment> attachments = attachmentRepository.findByUserIdAndUpdatedAtAfter(user.getId(), since);

        Map<String, List<TaskStep>> stepsByTask = new HashMap<>();
        Map<String, List<String>> tagIdsByTask = new HashMap<>();
        if (!tasks.isEmpty()) {
            List<String> taskIds = tasks.stream().map(TodoTask::getId).toList();
            for (TaskStep s : stepRepository.findByTaskIdIn(taskIds)) {
                stepsByTask.computeIfAbsent(s.getTask().getId(), k -> new ArrayList<>()).add(s);
            }
            for (Object[] row : taskRepository.findTagIdsByTaskIds(taskIds)) {
                tagIdsByTask.computeIfAbsent((String) row[0], k -> new ArrayList<>()).add((String) row[1]);
            }
        }

        List<TaskDto> taskDtos = tasks.stream()
                .map(t -> mapper.toDto(t, tagIdsByTask.getOrDefault(t.getId(), List.of()),
                        stepsByTask.getOrDefault(t.getId(), List.of()), 0))
                .toList();

        SyncDtos.SyncChangesResponse resp = new SyncDtos.SyncChangesResponse(
                Instant.now(),
                lists.stream().map(mapper::toDto).toList(),
                folders.stream().map(mapper::toDto).toList(),
                tags.stream().map(mapper::toDto).toList(),
                taskDtos,
                steps.stream().map(mapper::toDto).toList(),
                attachments.stream().map(a -> attachmentService.toDto(a, true)).toList());
        log.info("同步 pull 完成 userId={} lists={} folders={} tags={} tasks={} steps={} attachments={} serverTime={}",
                user.getId(), resp.lists().size(), resp.folders().size(), resp.tags().size(),
                resp.tasks().size(), resp.steps().size(), resp.attachments().size(), resp.serverTime());
        return resp;
    }

    /**
     * 批量上报：按 分组→清单→标签→任务→步骤 顺序应用。
     * 每条必须携带 updatedAt 并参与 LWW；归属、引用或唯一性不合法的条目进入 conflicts。
     */
    @Transactional
    public SyncDtos.PushResponse push(SyncDtos.PushRequest req) {
        Instant pushStartedAt = Instant.now();
        User user = currentUserService.get();
        log.info("同步 push 开始 userId={} folders={} lists={} tags={} tasks={} steps={}",
                user.getId(), req.folders().size(), req.lists().size(), req.tags().size(),
                req.tasks().size(), req.steps().size());
        List<SyncDtos.ConflictItem> conflicts = new ArrayList<>();

        for (SyncDtos.FolderUpsert u : req.folders()) {
            if (missingUpdatedAt(u.updatedAt())) {
                conflicts.add(new SyncDtos.ConflictItem("folder", String.valueOf(u.id()), "updatedAt 不能为空"));
                continue;
            }
            if (u.id() == null || (isBlank(u.name()) && !u.deleted())) {
                conflicts.add(new SyncDtos.ConflictItem("folder", String.valueOf(u.id()), "参数不完整"));
                continue;
            }
            Optional<Folder> existing = folderRepository.findById(u.id());
            if (existing.isPresent()) {
                Folder f = existing.get();
                if (!f.getUser().getId().equals(user.getId())) {
                    conflicts.add(new SyncDtos.ConflictItem("folder", u.id(), "不属于当前用户"));
                    continue;
                }
                if (losesLww(u.updatedAt(), f.getUpdatedAt())) {
                    conflicts.add(new SyncDtos.ConflictItem("folder", u.id(), "服务端版本更新"));
                    continue;
                }
                if (u.deleted()) {
                    folderService.delete(f);
                } else {
                    f.setDeleted(false);
                    f.setName(u.name().trim());
                    if (u.sortOrder() != null) {
                        f.setSortOrder(u.sortOrder());
                    }
                    folderRepository.save(f);
                }
            } else {
                folderRepository.save(Folder.builder()
                        .id(u.id()).user(user).name(safeName(u.name()))
                        .sortOrder(u.sortOrder()).deleted(u.deleted()).build());
            }
        }

        for (SyncDtos.ListUpsert u : req.lists()) {
            if (missingUpdatedAt(u.updatedAt())) {
                conflicts.add(new SyncDtos.ConflictItem("list", String.valueOf(u.id()), "updatedAt 不能为空"));
                continue;
            }
            if (u.id() == null || (isBlank(u.name()) && !u.deleted())) {
                conflicts.add(new SyncDtos.ConflictItem("list", String.valueOf(u.id()), "参数不完整"));
                continue;
            }
            if (!u.deleted() && u.folderId() != null
                    && folderRepository.findByIdAndUserId(u.folderId(), user.getId()).filter(f -> !f.isDeleted()).isEmpty()) {
                conflicts.add(new SyncDtos.ConflictItem("list", u.id(), "分组不存在或未同步: " + u.folderId()));
                continue;
            }
            String color = null;
            if (!u.deleted()) {
                try {
                    color = ListDto.validateColor(u.color());
                } catch (IllegalArgumentException e) {
                    conflicts.add(new SyncDtos.ConflictItem("list", u.id(), e.getMessage()));
                    continue;
                }
            }
            Optional<TodoList> existing = listRepository.findById(u.id());
            if (existing.isPresent()) {
                TodoList l = existing.get();
                if (!l.getUser().getId().equals(user.getId())) {
                    conflicts.add(new SyncDtos.ConflictItem("list", u.id(), "不属于当前用户"));
                    continue;
                }
                if (losesLww(u.updatedAt(), l.getUpdatedAt())) {
                    conflicts.add(new SyncDtos.ConflictItem("list", u.id(), "服务端版本更新"));
                    continue;
                }
                if (u.deleted()) {
                    listService.delete(l);
                } else {
                    l.setDeleted(false);
                    l.setName(u.name().trim());
                    l.setFolderId(u.folderId());
                    l.setColor(color);
                    l.setIcon(u.icon());
                    listRepository.save(l);
                }
            } else {
                listRepository.save(TodoList.builder()
                        .id(u.id()).user(user).name(safeName(u.name())).deleted(u.deleted())
                        .folderId(u.folderId()).color(color).icon(u.icon()).build());
            }
        }

        for (SyncDtos.TagUpsert u : req.tags()) {
            if (missingUpdatedAt(u.updatedAt())) {
                conflicts.add(new SyncDtos.ConflictItem("tag", String.valueOf(u.id()), "updatedAt 不能为空"));
                continue;
            }
            if (u.id() == null || (isBlank(u.name()) && !u.deleted())) {
                conflicts.add(new SyncDtos.ConflictItem("tag", String.valueOf(u.id()), "参数不完整"));
                continue;
            }
            Optional<Tag> existing = tagRepository.findById(u.id());
            if (existing.isPresent()) {
                Tag tag = existing.get();
                if (!tag.getUser().getId().equals(user.getId())) {
                    conflicts.add(new SyncDtos.ConflictItem("tag", u.id(), "不属于当前用户"));
                    continue;
                }
                if (losesLww(u.updatedAt(), tag.getUpdatedAt())) {
                    conflicts.add(new SyncDtos.ConflictItem("tag", u.id(), "服务端版本更新"));
                    continue;
                }
                if (u.deleted()) {
                    tag.setDeleted(true);
                } else {
                    String name = u.name().trim();
                    if (tagRepository.findByUserIdAndNameAndDeletedFalse(user.getId(), name)
                            .filter(other -> !other.getId().equals(u.id())).isPresent()) {
                        conflicts.add(new SyncDtos.ConflictItem("tag", u.id(), "标签已存在: " + name));
                        continue;
                    }
                    tag.setDeleted(false);
                    tag.setName(name);
                }
                tagRepository.save(tag);
            } else {
                String name = safeName(u.name());
                if (!u.deleted() && tagRepository.findByUserIdAndNameAndDeletedFalse(user.getId(), name).isPresent()) {
                    conflicts.add(new SyncDtos.ConflictItem("tag", u.id(), "标签已存在: " + name));
                    continue;
                }
                tagRepository.save(Tag.builder()
                        .id(u.id()).user(user).name(name).deleted(u.deleted()).build());
            }
        }

        for (SyncDtos.TaskUpsert u : req.tasks()) {
            if (missingUpdatedAt(u.updatedAt())) {
                conflicts.add(new SyncDtos.ConflictItem("task", String.valueOf(u.id()), "updatedAt 不能为空"));
                continue;
            }
            if (u.id() == null || (isBlank(u.title()) && !u.deleted() && !u.purged())) {
                conflicts.add(new SyncDtos.ConflictItem("task", String.valueOf(u.id()), "参数不完整"));
                continue;
            }
            boolean deleted = u.deleted() || u.purged();
            Optional<TodoList> listRef = Optional.empty();
            if (u.listId() != null) {
                Optional<TodoList> ownedList = listRepository.findByIdAndUserId(u.listId(), user.getId())
                        .filter(l -> !l.isDeleted());
                if (ownedList.isPresent()) {
                    listRef = ownedList;
                } else if (!deleted) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "清单不存在或未同步: " + u.listId()));
                    continue;
                }
                // 删除墓碑允许清单已不存在/已删除，此时 listRef 为空并按清除处理。
            }

            List<String> tagIds = List.of();
            if (!deleted && u.tagIds() != null) {
                List<String> requestedTags = u.tagIds().stream()
                        .filter(id -> id != null && !id.isBlank())
                        .map(String::trim)
                        .distinct()
                        .toList();
                if (!requestedTags.isEmpty()) {
                    List<Tag> owned = tagRepository.findByUserIdAndIdIn(user.getId(), requestedTags);
                    Set<String> ownedIds = owned.stream().map(Tag::getId).collect(Collectors.toSet());
                    List<String> unknown = requestedTags.stream().filter(id -> !ownedIds.contains(id)).toList();
                    if (!unknown.isEmpty()) {
                        conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "标签不存在或未同步: " + String.join(",", unknown)));
                        continue;
                    }
                    tagIds = requestedTags;
                }
            }

            String repeatWeekdays = null;
            int repeatOccurrence = 1;
            if (!deleted) {
                try {
                    repeatWeekdays = repeatTaskService.normalizeWeekdays(u.repeatWeekdays(), u.repeatType());
                    repeatOccurrence = repeatTaskService.validateAndNormalizeOccurrence(
                            u.repeatDayOfMonth(), u.repeatUntil(), u.repeatCount(), u.repeatOccurrence());
                } catch (IllegalArgumentException e) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), e.getMessage()));
                    continue;
                }
            }

            Optional<TodoTask> existing = taskRepository.findByIdForUpdate(u.id());
            if (existing.isPresent()) {
                TodoTask t = existing.get();
                if (!t.getUser().getId().equals(user.getId())) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "不属于当前用户"));
                    continue;
                }
                if (t.isPurged() && !deleted) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "任务已彻底删除"));
                    continue;
                }
                if (losesLww(u.updatedAt(), t.getUpdatedAt())) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "服务端版本更新"));
                    continue;
                }
                boolean purgeTransition = u.purged() && !t.isPurged();
                int effectiveRepeatOccurrence = u.repeatOccurrence() == null
                        ? Math.max(1, t.getRepeatOccurrence())
                        : repeatOccurrence;
                if (deleted && u.listId() == null && t.getList() != null) {
                    boolean currentListActive = listRepository.findByIdAndUserId(t.getList().getId(), user.getId())
                            .filter(l -> !l.isDeleted())
                            .isPresent();
                    if (!currentListActive) {
                        t.setList(null);
                    }
                }
                applyTask(t, u, listRef.orElse(null), tagIds, repeatWeekdays, effectiveRepeatOccurrence);
                if (deleted) {
                    taskRepository.save(t);
                } else {
                    repeatTaskService.applyCompletion(t, user, u.completed());
                }
                if (purgeTransition) {
                    purgeTaskDependents(t);
                }
            } else {
                TodoTask t = TodoTask.builder()
                        .id(u.id())
                        .user(user)
                        .title(safeName(u.title()))
                        .deleted(false)
                        .build();
                applyTask(t, u, listRef.orElse(null), tagIds, repeatWeekdays, repeatOccurrence);
                t = taskRepository.save(t);
                if (!deleted) {
                    repeatTaskService.applyCompletion(t, user, u.completed());
                } else if (u.purged()) {
                    purgeTaskDependents(t);
                }
            }
        }

        for (SyncDtos.StepUpsert u : req.steps()) {
            if (missingUpdatedAt(u.updatedAt())) {
                conflicts.add(new SyncDtos.ConflictItem("step", String.valueOf(u.id()), "updatedAt 不能为空"));
                continue;
            }
            if (u.id() == null || u.taskId() == null || (isBlank(u.title()) && !u.deleted())) {
                conflicts.add(new SyncDtos.ConflictItem("step", String.valueOf(u.id()), "参数不完整"));
                continue;
            }
            Optional<TodoTask> task = taskRepository.findByIdAndUserId(u.taskId(), user.getId());
            if (task.isEmpty()) {
                conflicts.add(new SyncDtos.ConflictItem("step", u.id(), "任务不存在或未同步: " + u.taskId()));
                continue;
            }
            if (task.get().isPurged() && !u.deleted()) {
                conflicts.add(new SyncDtos.ConflictItem("step", u.id(), "任务已彻底删除，不能激活步骤"));
                continue;
            }
            Optional<TaskStep> existing = stepRepository.findById(u.id());
            if (existing.isPresent()) {
                TaskStep s = existing.get();
                if (!s.getTask().getId().equals(task.get().getId())) {
                    conflicts.add(new SyncDtos.ConflictItem("step", u.id(), "步骤属于其他任务"));
                    continue;
                }
                if (losesLww(u.updatedAt(), s.getUpdatedAt())) {
                    conflicts.add(new SyncDtos.ConflictItem("step", u.id(), "服务端版本更新"));
                    continue;
                }
                if (u.deleted()) {
                    s.setDeleted(true);
                } else {
                    s.setDeleted(false);
                    s.setTitle(u.title().trim());
                    s.setCompleted(u.completed());
                }
                if (u.sortOrder() != null) {
                    s.setSortOrder(u.sortOrder());
                }
                stepRepository.save(s);
            } else {
                stepRepository.save(TaskStep.builder()
                        .id(u.id()).task(task.get()).title(safeName(u.title()))
                        .completed(u.completed()).sortOrder(u.sortOrder()).deleted(u.deleted()).build());
            }
        }

        for (SyncDtos.ConflictItem c : conflicts) {
            log.warn("同步 push 冲突 userId={} type={} id={} reason={}", user.getId(), c.type(), c.id(), c.reason());
        }
        log.info("同步 push 完成 userId={} 冲突 {} 条 serverTime={}", user.getId(), conflicts.size(), Instant.now());
        return new SyncDtos.PushResponse(pushStartedAt, conflicts);
    }

    /** 应用任务字段；完成态转换由调用方决定是否走共享重复服务。 */
    private void applyTask(TodoTask t, SyncDtos.TaskUpsert u, TodoList list, List<String> tagIds,
                           String repeatWeekdays, int repeatOccurrence) {
        if (u.deleted() || u.purged()) {
            // 删除墓碑不主动清空有效清单；仅显式携带的 listId 无效时清空。
            if (u.listId() != null) {
                t.setList(list);
            }
            t.setDeleted(true);
            if (u.purged()) {
                t.setPurged(true);
            }
            return;
        }
        t.setList(list);
        t.setDeleted(false);
        t.setPurged(false);
        t.setTitle(u.title().trim());
        t.setNotes(u.notes());
        t.setDueDate(u.dueDate());
        t.setDueTime(u.dueTime());
        t.setDueEndTime(u.dueEndTime());
        t.setReminderAt(u.reminderAt());
        Priority priority = resolvePriority(u.priority(), u.important());
        t.setPriority(priority);
        t.setImportant(priority == Priority.HIGH);
        t.setMyDayDate(u.myDayDate());
        t.setRepeatType(parseRepeatLenient(u.repeatType()));
        t.setRepeatInterval(u.repeatInterval() == null || u.repeatInterval() <= 0 ? 1 : u.repeatInterval());
        t.setRepeatWeekdays(repeatWeekdays);
        t.setRepeatDayOfMonth(u.repeatDayOfMonth());
        t.setRepeatUntil(u.repeatUntil());
        t.setRepeatCount(u.repeatCount());
        t.setRepeatOccurrence(repeatOccurrence);
        t.setSortOrder(u.sortOrder());
        if (u.tagIds() != null) {
            t.setTagIds(new ArrayList<>(tagIds));
        }
    }

    private void purgeTaskDependents(TodoTask task) {
        attachmentService.purgeForTask(task.getId());
        for (TaskStep step : stepRepository.findByTaskIdAndDeletedFalseOrderBySortOrderAscCreatedAtAsc(task.getId())) {
            step.setDeleted(true);
            stepRepository.save(step);
        }
    }

    private Priority resolvePriority(Priority priority, Boolean important) {
        if (priority != null) {
            return priority;
        }
        return Boolean.TRUE.equals(important) ? Priority.HIGH : Priority.NONE;
    }

    /** LWW 判定：服务端已存在更新版本时，客户端写入失败。 */
    private boolean losesLww(Instant incomingUpdatedAt, Instant storedUpdatedAt) {
        return incomingUpdatedAt.isBefore(storedUpdatedAt);
    }

    /** 宽松解析重复类型：空白或非法值一律回退 NONE（同步协议容错，不抛异常） */
    private RepeatType parseRepeatLenient(String value) {
        if (value == null || value.isBlank()) {
            return RepeatType.NONE;
        }
        if (repeatTaskService.isWeekdaysAlias(value)) {
            return RepeatType.DAILY;
        }
        try {
            return RepeatType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return RepeatType.NONE;
        }
    }

    private boolean missingUpdatedAt(Instant updatedAt) {
        return updatedAt == null;
    }

    private String safeName(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
