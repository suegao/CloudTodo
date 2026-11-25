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

    /**
     * 增量拉取：返回当前用户 updatedAt 晚于 since 的全部变更（含软删除），
     * 任务内联全量步骤；响应 serverTime 为下次 pull 的水位线。
     *
     * @param sinceParam ISO8601 时间字符串；首次同步传 epoch 全量拉取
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

        // 任务内联全量步骤（含已删除）与标签引用，客户端可直接整体替换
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
     * 批量上报：按 分组→清单→任务→步骤 顺序应用（依赖引用先建），
     * 每条按 updatedAt 做最后写入优先(LWW)，服务端版本更新或归属不符的条目进入 conflicts。
     *
     * @param req 客户端本地变更集合（客户端生成 UUID 主键）
     */
    @Transactional
    public SyncDtos.PushResponse push(SyncDtos.PushRequest req) {
        User user = currentUserService.get();
        log.info("同步 push 开始 userId={} folders={} lists={} tags={} tasks={} steps={}",
                user.getId(), req.folders().size(), req.lists().size(), req.tags().size(),
                req.tasks().size(), req.steps().size());
        List<SyncDtos.ConflictItem> conflicts = new ArrayList<>();

        // 1. 分组（清单可能引用分组，先处理）
        for (SyncDtos.FolderUpsert u : req.folders()) {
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
                    f.setDeleted(true);
                } else {
                    f.setDeleted(false);
                    f.setName(u.name().trim());
                }
                if (u.sortOrder() != null) {
                    f.setSortOrder(u.sortOrder());
                }
                folderRepository.save(f);
            } else {
                folderRepository.save(Folder.builder()
                        .id(u.id()).user(user).name(u.name().trim())
                        .sortOrder(u.sortOrder()).deleted(u.deleted()).build());
            }
        }

        for (SyncDtos.ListUpsert u : req.lists()) {
            if (u.id() == null || (isBlank(u.name()) && !u.deleted())) {
                conflicts.add(new SyncDtos.ConflictItem("list", String.valueOf(u.id()), "参数不完整"));
                continue;
            }
            if (u.folderId() != null && folderRepository.findByIdAndUserId(u.folderId(), user.getId()).isEmpty()) {
                conflicts.add(new SyncDtos.ConflictItem("list", u.id(), "分组不存在或未同步: " + u.folderId()));
                continue;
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
                    l.setDeleted(true);
                } else {
                    l.setDeleted(false);
                    l.setName(u.name().trim());
                    l.setFolderId(u.folderId());
                    l.setColor(u.color());
                    l.setIcon(u.icon());
                }
                listRepository.save(l);
            } else {
                listRepository.save(TodoList.builder()
                        .id(u.id()).user(user).name(u.name().trim()).deleted(u.deleted())
                        .folderId(u.folderId()).color(u.color()).icon(u.icon()).build());
            }
        }

        for (SyncDtos.TagUpsert u : req.tags()) {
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
                    tag.setDeleted(false);
                    tag.setName(u.name().trim());
                }
                tagRepository.save(tag);
            } else {
                tagRepository.save(Tag.builder()
                        .id(u.id()).user(user).name(u.name().trim()).deleted(u.deleted()).build());
            }
        }

        for (SyncDtos.TaskUpsert u : req.tasks()) {
            if (u.id() == null || (isBlank(u.title()) && !u.deleted())) {
                conflicts.add(new SyncDtos.ConflictItem("task", String.valueOf(u.id()), "参数不完整"));
                continue;
            }
            Optional<TodoList> listRef = Optional.empty();
            if (u.listId() != null) {
                listRef = listRepository.findByIdAndUserId(u.listId(), user.getId());
                if (listRef.isEmpty()) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "清单不存在或未同步: " + u.listId()));
                    continue;
                }
            }
            // 标签引用校验：标签必须已同步存在（软删的标签仍保留引用，故不过滤 deleted）
            List<String> tagIds = List.of();
            if (u.tagIds() != null && !u.tagIds().isEmpty()) {
                List<Tag> owned = tagRepository.findByUserIdAndIdIn(user.getId(), u.tagIds());
                Set<String> ownedIds = owned.stream().map(Tag::getId).collect(Collectors.toSet());
                List<String> unknown = u.tagIds().stream().filter(id -> !ownedIds.contains(id)).toList();
                if (!unknown.isEmpty()) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "标签不存在或未同步: " + String.join(",", unknown)));
                    continue;
                }
                tagIds = List.copyOf(u.tagIds());
            }
            Optional<TodoTask> existing = taskRepository.findById(u.id());
            if (existing.isPresent()) {
                TodoTask t = existing.get();
                if (!t.getUser().getId().equals(user.getId())) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "不属于当前用户"));
                    continue;
                }
                if (t.isPurged() && !u.deleted()) {
                    // 已彻底清除的任务不允许经同步复活
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "任务已彻底删除"));
                    continue;
                }
                if (losesLww(u.updatedAt(), t.getUpdatedAt())) {
                    conflicts.add(new SyncDtos.ConflictItem("task", u.id(), "服务端版本更新"));
                    continue;
                }
                applyTask(t, u, listRef.orElse(null), tagIds);
                taskRepository.save(t);
            } else {
                TodoTask t = TodoTask.builder()
                        .id(u.id())
                        .user(user)
                        .deleted(false)
                        .build();
                applyTask(t, u, listRef.orElse(null), tagIds);
                taskRepository.save(t);
            }
        }

        for (SyncDtos.StepUpsert u : req.steps()) {
            if (u.id() == null || u.taskId() == null || (isBlank(u.title()) && !u.deleted())) {
                conflicts.add(new SyncDtos.ConflictItem("step", String.valueOf(u.id()), "参数不完整"));
                continue;
            }
            Optional<TodoTask> task = taskRepository.findByIdAndUserId(u.taskId(), user.getId());
            if (task.isEmpty()) {
                conflicts.add(new SyncDtos.ConflictItem("step", u.id(), "任务不存在或未同步: " + u.taskId()));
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
                        .id(u.id()).task(task.get()).title(u.title().trim())
                        .completed(u.completed()).sortOrder(u.sortOrder()).deleted(u.deleted()).build());
            }
        }

        for (SyncDtos.ConflictItem c : conflicts) {
            log.warn("同步 push 冲突 userId={} type={} id={} reason={}", user.getId(), c.type(), c.id(), c.reason());
        }
        log.info("同步 push 完成 userId={} 冲突 {} 条 serverTime={}", user.getId(), conflicts.size(), Instant.now());
        return new SyncDtos.PushResponse(Instant.now(), conflicts);
    }

    /** 将上报项应用到已有/新建任务实体（软删除、字段全量覆盖、完成时间转换） */
    private void applyTask(TodoTask t, SyncDtos.TaskUpsert u, TodoList list, List<String> tagIds) {
        t.setList(list);
        if (u.deleted()) {
            t.setDeleted(true);
        } else {
            t.setDeleted(false);
            t.setTitle(u.title().trim());
            t.setNotes(u.notes());
            t.setDueDate(u.dueDate());
            t.setDueTime(u.dueTime());
            t.setDueEndTime(u.dueEndTime());
            t.setReminderAt(u.reminderAt());
            t.setImportant(u.important());
            t.setMyDayDate(u.myDayDate());
            if (t.isCompleted() != u.completed()) {
                t.setCompleted(u.completed());
                t.setCompletedAt(u.completed() ? Instant.now() : null);
            }
            t.setRepeatType(parseRepeatLenient(u.repeatType()));
            t.setRepeatInterval(u.repeatInterval() == null || u.repeatInterval() <= 0 ? 1 : u.repeatInterval());
            t.setSortOrder(u.sortOrder());
            // 标签引用全量替换（null 表示本次不携带标签，保持原值）
            if (u.tagIds() != null) {
                t.setTagIds(new ArrayList<>(tagIds));
            }
        }
    }

    /** LWW 判定：服务端已存在更新版本时，客户端写入失败 */
    private boolean losesLww(Instant incomingUpdatedAt, Instant storedUpdatedAt) {
        return incomingUpdatedAt != null && incomingUpdatedAt.isBefore(storedUpdatedAt);
    }

    /** 宽松解析重复类型：空白或非法值一律回退 NONE（同步协议容错，不抛异常） */
    private RepeatType parseRepeatLenient(String value) {
        if (value == null || value.isBlank()) {
            return RepeatType.NONE;
        }
        try {
            return RepeatType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return RepeatType.NONE;
        }
    }

    /** 空白判断（null 或全空白） */
    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
