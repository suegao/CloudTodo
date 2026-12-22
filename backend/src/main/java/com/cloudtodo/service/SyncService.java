package com.cloudtodo.service;

import com.cloudtodo.dto.AttachmentDto;
import com.cloudtodo.dto.FocusSessionDto;
import com.cloudtodo.dto.FolderDto;
import com.cloudtodo.dto.HabitCheckinDto;
import com.cloudtodo.dto.HabitDto;
import com.cloudtodo.dto.ListDto;
import com.cloudtodo.dto.StepDto;
import com.cloudtodo.dto.SyncDtos;
import com.cloudtodo.dto.TagDto;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.entity.Attachment;
import com.cloudtodo.entity.FocusSession;
import com.cloudtodo.entity.FocusStatus;
import com.cloudtodo.entity.Folder;
import com.cloudtodo.entity.Habit;
import com.cloudtodo.entity.HabitCheckin;
import com.cloudtodo.entity.Priority;
import com.cloudtodo.entity.RepeatType;
import com.cloudtodo.entity.Tag;
import com.cloudtodo.entity.TaskStep;
import com.cloudtodo.entity.TodoList;
import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.entity.User;
import com.cloudtodo.repository.AttachmentRepository;
import com.cloudtodo.repository.FocusSessionRepository;
import com.cloudtodo.repository.FolderRepository;
import com.cloudtodo.repository.HabitCheckinRepository;
import com.cloudtodo.repository.HabitRepository;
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
import java.time.LocalDateTime;
import java.time.ZoneOffset;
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
    private final HabitRepository habitRepository;
    private final HabitCheckinRepository habitCheckinRepository;
    private final FocusSessionRepository focusSessionRepository;
    private final AttachmentService attachmentService;
    private final CurrentUserService currentUserService;
    private final TaskMapper mapper;
    private final FocusHabitMapper focusHabitMapper;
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
        log.info("同步 pull 开始 userId={} since={}", user.getId(), since.atZone(java.time.ZoneOffset.UTC).toLocalDateTime());

        List<TodoList> lists = listRepository.findByUserExternalIdAndUpdateTimeAfter(user.getId(), since.atZone(java.time.ZoneOffset.UTC).toLocalDateTime());
        List<Folder> folders = folderRepository.findByUserExternalIdAndUpdateTimeAfter(user.getId(), since.atZone(java.time.ZoneOffset.UTC).toLocalDateTime());
        List<Tag> tags = tagRepository.findByUserExternalIdAndUpdateTimeAfter(user.getId(), since.atZone(java.time.ZoneOffset.UTC).toLocalDateTime());
        List<TodoTask> tasks = taskRepository.findByUserExternalIdAndUpdateTimeAfter(user.getId(), since.atZone(java.time.ZoneOffset.UTC).toLocalDateTime());
        List<TaskStep> steps = stepRepository.findByTaskUserExternalIdAndUpdateTimeAfter(user.getId(), since.atZone(java.time.ZoneOffset.UTC).toLocalDateTime());
        List<Attachment> attachments = attachmentRepository.findByUserExternalIdAndUpdateTimeAfter(user.getId(), since.atZone(java.time.ZoneOffset.UTC).toLocalDateTime());
        List<Habit> habits = habitRepository.findByUserExternalIdAndUpdateTimeAfter(user.getId(), since.atZone(java.time.ZoneOffset.UTC).toLocalDateTime());
        List<HabitCheckin> habitCheckins = habitCheckinRepository.findByUserExternalIdAndUpdateTimeAfter(user.getId(), since.atZone(java.time.ZoneOffset.UTC).toLocalDateTime());
        List<FocusSession> focusSessions = focusSessionRepository.findByUserExternalIdAndUpdateTimeAfter(user.getId(), since.atZone(java.time.ZoneOffset.UTC).toLocalDateTime());

        Map<Long, List<TaskStep>> stepsByTask = new HashMap<>();
        Map<Long, List<Long>> tagIdsByTask = new HashMap<>();
        if (!tasks.isEmpty()) {
            List<Long> taskIds = tasks.stream().map(TodoTask::getIdInternal).toList();
            for (TaskStep s : stepRepository.findByTaskIdIn(taskIds)) {
                stepsByTask.computeIfAbsent(s.getTask().getIdInternal(), k -> new ArrayList<>()).add(s);
            }
            for (Object[] row : taskRepository.findTagIdsByTaskIds(taskIds)) {
                tagIdsByTask.computeIfAbsent(((Number) row[0]).longValue(), k -> new ArrayList<>()).add(((Number) row[1]).longValue());
            }
        }

        List<TaskDto> taskDtos = tasks.stream()
                .map(t -> mapper.toDto(t, tagIdsByTask.getOrDefault(t.getIdInternal(), List.of()),
                        stepsByTask.getOrDefault(t.getIdInternal(), List.of()), 0))
                .toList();

        SyncDtos.SyncChangesResponse resp = new SyncDtos.SyncChangesResponse(
                Instant.now(),
                lists.stream().map(mapper::toDto).toList(),
                folders.stream().map(mapper::toDto).toList(),
                tags.stream().map(mapper::toDto).toList(),
                taskDtos,
                steps.stream().map(mapper::toDto).toList(),
                attachments.stream().map(a -> attachmentService.toDto(a, true)).toList(),
                habits.stream().map(focusHabitMapper::toDto).toList(),
                habitCheckins.stream().map(focusHabitMapper::toDto).toList(),
                focusSessions.stream().map(focusHabitMapper::toDto).toList());
        log.info("同步 pull 完成 userId={} lists={} folders={} tags={} tasks={} steps={} attachments={} habits={} checkins={} focusSessions={} serverTime={}",
                user.getId(), resp.lists().size(), resp.folders().size(), resp.tags().size(),
                resp.tasks().size(), resp.steps().size(), resp.attachments().size(), resp.habits().size(),
                resp.habitCheckins().size(), resp.focusSessions().size(), resp.serverTime());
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
            Optional<Folder> existing = folderRepository.findByExternalId(u.id());
            if (existing.isPresent()) {
                Folder f = existing.get();
                if (!f.getUser().getIdInternal().equals(user.getIdInternal())) {
                    conflicts.add(new SyncDtos.ConflictItem("folder", u.id(), "不属于当前用户"));
                    continue;
                }
                if (losesLww(u.updatedAt(), f.getUpdateTime().toInstant(ZoneOffset.UTC))) {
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
                        .externalId(u.id()).user(user).name(safeName(u.name()))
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
                    && folderRepository.findByExternalIdAndUserExternalId(u.folderId(), user.getId()).filter(f -> !f.getDeleted()).isEmpty()) {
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
            Optional<TodoList> existing = listRepository.findByExternalId(u.id());
            if (existing.isPresent()) {
                TodoList l = existing.get();
                if (!l.getUser().getIdInternal().equals(user.getIdInternal())) {
                    conflicts.add(new SyncDtos.ConflictItem("list", u.id(), "不属于当前用户"));
                    continue;
                }
                if (losesLww(u.updatedAt(), l.getUpdateTime().toInstant(ZoneOffset.UTC))) {
                    conflicts.add(new SyncDtos.ConflictItem("list", u.id(), "服务端版本更新"));
                    continue;
                }
                if (u.deleted()) {
                    listService.delete(l);
                } else {
                    l.setDeleted(false);
                    l.setName(u.name().trim());
                    l.setFolder(u.folderId() == null ? null : folderRepository.findByExternalIdAndUserExternalId(u.folderId(), user.getId()).orElse(null));
                    l.setColor(color);
                    l.setIcon(u.icon());
                    listRepository.save(l);
                }
            } else {
                listRepository.save(TodoList.builder()
                        .externalId(u.id()).user(user).name(safeName(u.name())).deleted(u.deleted())
                        .folder(u.folderId() == null ? null : folderRepository.findByExternalIdAndUserExternalId(u.folderId(), user.getId()).orElse(null))
                        .color(color).icon(u.icon()).build());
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
            Optional<Tag> existing = tagRepository.findByExternalId(u.id());
            if (existing.isPresent()) {
                Tag tag = existing.get();
                if (!tag.getUser().getIdInternal().equals(user.getIdInternal())) {
                    conflicts.add(new SyncDtos.ConflictItem("tag", u.id(), "不属于当前用户"));
                    continue;
                }
                if (losesLww(u.updatedAt(), tag.getUpdateTime().toInstant(ZoneOffset.UTC))) {
                    conflicts.add(new SyncDtos.ConflictItem("tag", u.id(), "服务端版本更新"));
                    continue;
                }
                if (u.deleted()) {
                    tag.setDeleted(true);
                } else {
                    String name = u.name().trim();
                    if (tagRepository.findByUserExternalIdAndNameAndDeletedFalse(user.getId(), name)
                            .filter(other -> !other.getExternalId().equals(u.id())).isPresent()) {
                        conflicts.add(new SyncDtos.ConflictItem("tag", u.id(), "标签已存在: " + name));
                        continue;
                    }
                    tag.setDeleted(false);
                    tag.setName(name);
                }
                tagRepository.save(tag);
            } else {
                String name = safeName(u.name());
                if (!u.deleted() && tagRepository.findByUserExternalIdAndNameAndDeletedFalse(user.getId(), name).isPresent()) {
                    conflicts.add(new SyncDtos.ConflictItem("tag", u.id(), "标签已存在: " + name));
                    continue;
                }
                tagRepository.save(Tag.builder()
                        .externalId(u.id()).user(user).name(name).deleted(u.deleted()).build());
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
                Optional<TodoList> ownedList = listRepository.findByExternalIdAndUserExternalId(u.listId(), user.getId())
                        .filter(l -> !l.getDeleted());
                if (ownedList.isPresent()) {
                    listRef = ownedList;
                } else if (!deleted) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "清单不存在或未同步: " + u.listId()));
                    continue;
                }
                // 删除墓碑允许清单已不存在/已删除，此时 listRef 为空并按清除处理。
            }

            List<Long> tagIds = List.of();
            if (!deleted && u.tagIds() != null) {
                List<String> requestedTags = u.tagIds().stream()
                        .filter(id -> id != null && !id.isBlank())
                        .map(String::trim)
                        .distinct()
                        .toList();
                if (!requestedTags.isEmpty()) {
                    List<Tag> owned = tagRepository.findByUserExternalIdAndExternalIdIn(user.getId(), requestedTags);
                    Set<String> ownedIds = owned.stream().map(Tag::getExternalId).collect(Collectors.toSet());
                    List<String> unknown = requestedTags.stream().filter(id -> !ownedIds.contains(id)).toList();
                    if (!unknown.isEmpty()) {
                        conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "标签不存在或未同步: " + String.join(",", unknown)));
                        continue;
                    }
                    tagIds = owned.stream().filter(t -> requestedTags.contains(t.getExternalId())).map(Tag::getIdInternal).toList();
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

            Optional<TodoTask> existing = taskRepository.findByExternalIdForUpdate(u.id());
            if (existing.isPresent()) {
                TodoTask t = existing.get();
                if (!t.getUser().getIdInternal().equals(user.getIdInternal())) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "不属于当前用户"));
                    continue;
                }
                if (t.getPurged() && !deleted) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "任务已彻底删除"));
                    continue;
                }
                if (losesLww(u.updatedAt(), t.getUpdateTime().toInstant(ZoneOffset.UTC))) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "服务端版本更新"));
                    continue;
                }
                boolean purgeTransition = u.purged() && !t.getPurged();
                int effectiveRepeatOccurrence = u.repeatOccurrence() == null
                        ? Math.max(1, t.getRepeatOccurrence())
                        : repeatOccurrence;
                if (deleted && u.listId() == null && t.getList() != null) {
                    boolean currentListActive = listRepository.findByExternalIdAndUserExternalId(t.getList().getId(), user.getId())
                            .filter(l -> !l.getDeleted())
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
                        .externalId(u.id())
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
            Optional<TodoTask> task = taskRepository.findByExternalIdAndUserExternalId(u.taskId(), user.getId());
            if (task.isEmpty()) {
                conflicts.add(new SyncDtos.ConflictItem("step", u.id(), "任务不存在或未同步: " + u.taskId()));
                continue;
            }
            if (task.get().getPurged() && !u.deleted()) {
                conflicts.add(new SyncDtos.ConflictItem("step", u.id(), "任务已彻底删除，不能激活步骤"));
                continue;
            }
            Optional<TaskStep> existing = stepRepository.findByExternalId(u.id());
            if (existing.isPresent()) {
                TaskStep s = existing.get();
                if (!s.getTask().getIdInternal().equals(task.get().getId())) {
                    conflicts.add(new SyncDtos.ConflictItem("step", u.id(), "步骤属于其他任务"));
                    continue;
                }
                if (losesLww(u.updatedAt(), s.getUpdateTime().toInstant(ZoneOffset.UTC))) {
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
                        .externalId(u.id()).task(task.get()).title(safeName(u.title()))
                        .completed(u.completed()).sortOrder(u.sortOrder()).deleted(u.deleted()).build());
            }
        }

        for (SyncDtos.HabitUpsert u : req.habits()) {
            if (missingUpdatedAt(u.updatedAt())) {
                conflicts.add(new SyncDtos.ConflictItem("habit", String.valueOf(u.id()), "updatedAt 不能为空"));
                continue;
            }
            if (u.id() == null || (isBlank(u.name()) && !u.deleted())) {
                conflicts.add(new SyncDtos.ConflictItem("habit", String.valueOf(u.id()), "参数不完整"));
                continue;
            }
            // 与 REST 的 @NotBlank/@Size 对齐：sync 也必须拦住超长值，
            // 否则整批 push 会因数据库列长度报错返回 500，客户端的 dirty 队列会一直重试却永远同步不上去。
            String name = null;
            String icon = null;
            String color = null;
            if (!u.deleted()) {
                name = u.name().trim();
                if (name.length() > 128) {
                    conflicts.add(new SyncDtos.ConflictItem("habit", u.id(), "习惯名称最长 128 字符"));
                    continue;
                }
                icon = u.icon() == null ? null : u.icon().trim();
                if (icon != null && icon.length() > 32) {
                    conflicts.add(new SyncDtos.ConflictItem("habit", u.id(), "习惯图标最长 32 字符"));
                    continue;
                }
                try {
                    color = HabitDto.validateColor(u.color());
                } catch (IllegalArgumentException e) {
                    conflicts.add(new SyncDtos.ConflictItem("habit", u.id(), e.getMessage()));
                    continue;
                }
            }
            Optional<Habit> existing = habitRepository.findByExternalId(u.id());
            if (existing.isPresent()) {
                Habit habit = existing.get();
                if (!habit.getUser().getIdInternal().equals(user.getIdInternal())) {
                    conflicts.add(new SyncDtos.ConflictItem("habit", u.id(), "不属于当前用户"));
                    continue;
                }
                if (losesLww(u.updatedAt(), habit.getUpdateTime().toInstant(ZoneOffset.UTC))) {
                    conflicts.add(new SyncDtos.ConflictItem("habit", u.id(), "服务端版本更新"));
                    continue;
                }
                if (u.deleted()) {
                    habit.setDeleted(true);
                } else {
                    habit.setDeleted(false);
                    habit.setName(name);
                    habit.setIcon(icon);
                    habit.setColor(color);
                    habit.setArchived(u.archived());
                }
                habitRepository.save(habit);
            } else {
                habitRepository.save(Habit.builder()
                        .externalId(u.id()).user(user).name(safeName(name))
                        .icon(icon).color(color).archived(u.archived()).deleted(u.deleted()).build());
            }
        }

        for (SyncDtos.HabitCheckinUpsert u : req.habitCheckins()) {
            if (missingUpdatedAt(u.updatedAt())) {
                conflicts.add(new SyncDtos.ConflictItem("habit_checkin", String.valueOf(u.id()), "updatedAt 不能为空"));
                continue;
            }
            if (u.id() == null || u.habitId() == null || u.checkinDate() == null) {
                conflicts.add(new SyncDtos.ConflictItem("habit_checkin", String.valueOf(u.id()), "参数不完整"));
                continue;
            }
            Optional<Habit> habitRef = habitRepository.findByExternalIdAndUserExternalId(u.habitId(), user.getId());
            if (habitRef.isEmpty()) {
                conflicts.add(new SyncDtos.ConflictItem("habit_checkin", u.id(), "习惯不存在或未同步: " + u.habitId()));
                continue;
            }
            Habit habit = habitRef.get();
            if (Boolean.TRUE.equals(habit.getDeleted()) && !u.deleted()) {
                conflicts.add(new SyncDtos.ConflictItem("habit_checkin", u.id(), "习惯已删除，不能激活打卡"));
                continue;
            }
            if (u.completed() && Boolean.TRUE.equals(habit.getArchived()) && !u.deleted()) {
                conflicts.add(new SyncDtos.ConflictItem("habit_checkin", u.id(), "习惯已归档，不能新增打卡"));
                continue;
            }
            Optional<HabitCheckin> existing = habitCheckinRepository.findByExternalId(u.id());
            if (existing.isEmpty()) {
                Optional<HabitCheckin> sameDate = habitCheckinRepository.findByHabitExternalIdAndCheckinDate(u.habitId(), u.checkinDate());
                if (sameDate.isPresent()) {
                    conflicts.add(new SyncDtos.ConflictItem("habit_checkin", u.id(), "该日期已存在打卡记录: " + u.checkinDate()));
                    continue;
                }
            }
            if (existing.isPresent()) {
                HabitCheckin checkin = existing.get();
                if (!checkin.getUser().getIdInternal().equals(user.getIdInternal())
                        || !checkin.getHabit().getIdInternal().equals(habit.getIdInternal())) {
                    conflicts.add(new SyncDtos.ConflictItem("habit_checkin", u.id(), "打卡记录不属于当前用户或习惯"));
                    continue;
                }
                if (losesLww(u.updatedAt(), checkin.getUpdateTime().toInstant(ZoneOffset.UTC))) {
                    conflicts.add(new SyncDtos.ConflictItem("habit_checkin", u.id(), "服务端版本更新"));
                    continue;
                }
                checkin.setDeleted(u.deleted());
                checkin.setCompleted(u.completed());
                checkin.setCheckedAt(u.completed() ? toUtc(u.checkedAt() == null ? Instant.now() : u.checkedAt()) : null);
                habitCheckinRepository.save(checkin);
            } else {
                habitCheckinRepository.save(HabitCheckin.builder()
                        .externalId(u.id()).user(user).habit(habit).checkinDate(u.checkinDate())
                        .completed(u.completed())
                        .checkedAt(u.completed() ? toUtc(u.checkedAt() == null ? Instant.now() : u.checkedAt()) : null)
                        .deleted(u.deleted()).build());
            }
        }

        for (SyncDtos.FocusSessionUpsert u : req.focusSessions()) {
            if (missingUpdatedAt(u.updatedAt())) {
                conflicts.add(new SyncDtos.ConflictItem("focus_session", String.valueOf(u.id()), "updatedAt 不能为空"));
                continue;
            }
            if (u.id() == null) {
                conflicts.add(new SyncDtos.ConflictItem("focus_session", null, "id 不能为空"));
                continue;
            }
            Optional<FocusSession> existing = focusSessionRepository.findByExternalId(u.id());
            if (existing.isPresent()) {
                FocusSession session = existing.get();
                if (!session.getUser().getIdInternal().equals(user.getIdInternal())) {
                    conflicts.add(new SyncDtos.ConflictItem("focus_session", u.id(), "不属于当前用户"));
                    continue;
                }
                if (losesLww(u.updatedAt(), session.getUpdateTime().toInstant(ZoneOffset.UTC))) {
                    conflicts.add(new SyncDtos.ConflictItem("focus_session", u.id(), "服务端版本更新"));
                    continue;
                }
                if (u.deleted()) {
                    session.setDeleted(true);
                    focusSessionRepository.save(session);
                    continue;
                }
            }
            if (u.focusDate() == null || u.startedAt() == null || u.endedAt() == null || isBlank(u.status())) {
                conflicts.add(new SyncDtos.ConflictItem("focus_session", u.id(), "参数不完整"));
                continue;
            }
            FocusStatus status;
            try {
                status = FocusStatus.valueOf(u.status().trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                conflicts.add(new SyncDtos.ConflictItem("focus_session", u.id(), "专注状态不正确"));
                continue;
            }
            if (u.plannedDurationSeconds() < 60 || u.plannedDurationSeconds() > 7200
                    || u.actualDurationSeconds() < 0 || u.actualDurationSeconds() > 86400
                    || u.endedAt().isBefore(u.startedAt())) {
                conflicts.add(new SyncDtos.ConflictItem("focus_session", u.id(), "时长或时间区间不合法"));
                continue;
            }
            TodoTask taskRef = null;
            if (u.taskId() != null && !u.taskId().isBlank()) {
                Optional<TodoTask> task = taskRepository.findByExternalIdAndUserExternalId(u.taskId(), user.getId());
                if (task.isEmpty() || Boolean.TRUE.equals(task.get().getDeleted())) {
                    conflicts.add(new SyncDtos.ConflictItem("focus_session", u.id(), "任务不存在或已删除: " + u.taskId()));
                    continue;
                }
                taskRef = task.get();
            }
            String taskTitle = taskRef == null ? "自由专注" : taskRef.getTitle();
            if (existing.isPresent()) {
                FocusSession session = existing.get();
                session.setTask(taskRef);
                session.setTaskTitle(taskTitle);
                session.setFocusDate(u.focusDate());
                session.setStartedAt(toUtc(u.startedAt()));
                session.setEndedAt(toUtc(u.endedAt()));
                session.setPlannedDurationSeconds(u.plannedDurationSeconds());
                session.setActualDurationSeconds(u.actualDurationSeconds());
                session.setFocusStatus(status);
                session.setDeleted(false);
                focusSessionRepository.save(session);
            } else {
                focusSessionRepository.save(FocusSession.builder()
                        .externalId(u.id()).user(user).task(taskRef).taskTitle(taskTitle)
                        .focusDate(u.focusDate()).startedAt(toUtc(u.startedAt())).endedAt(toUtc(u.endedAt()))
                        .plannedDurationSeconds(u.plannedDurationSeconds())
                        .actualDurationSeconds(u.actualDurationSeconds()).focusStatus(status).deleted(false).build());
            }
        }

        for (SyncDtos.ConflictItem c : conflicts) {
            log.warn("同步 push 冲突 userId={} type={} id={} reason={}", user.getId(), c.type(), c.id(), c.reason());
        }
        log.info("同步 push 完成 userId={} 冲突 {} 条 serverTime={}", user.getId(), conflicts.size(), Instant.now());
        return new SyncDtos.PushResponse(pushStartedAt, conflicts);
    }

    /** 应用任务字段；完成态转换由调用方决定是否走共享重复服务。 */
    private void applyTask(TodoTask t, SyncDtos.TaskUpsert u, TodoList list, List<Long> tagIds,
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
        attachmentService.purgeForTask(task.getIdInternal());
        for (TaskStep step : stepRepository.findByTaskIdAndDeletedFalseOrderBySortOrderAscCreateTimeAsc(task.getIdInternal())) {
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

    private static LocalDateTime toUtc(Instant value) {
        return LocalDateTime.ofInstant(value, ZoneOffset.UTC);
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
