package com.cloudtodo.service;

import com.cloudtodo.dto.ListDto;
import com.cloudtodo.entity.TodoList;
import com.cloudtodo.entity.TodoTask;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.FolderRepository;
import com.cloudtodo.repository.TodoListRepository;
import com.cloudtodo.repository.TodoTaskRepository;
import com.cloudtodo.util.CurrentUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 任务清单服务（增删改查、分组/颜色/图标，按当前登录用户隔离）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TodoListService {

    private final TodoListRepository listRepository;
    private final FolderRepository folderRepository;
    private final TodoTaskRepository taskRepository;
    private final CurrentUserService currentUserService;

    private static Instant toInstant(LocalDateTime v) { return v == null ? null : v.toInstant(ZoneOffset.UTC); }

    /** 当前用户的清单列表（最近更新在前） */
    @Transactional(readOnly = true)
    public List<ListDto> listForCurrentUser() {
        User user = currentUserService.get();
        List<ListDto> result = listRepository.findByUserExternalIdAndDeletedFalseOrderByUpdateTimeDesc(user.getId())
                .stream()
                .map(l -> new ListDto(l.getId(), l.getName(), toInstant(l.getCreateTime()), toInstant(l.getUpdateTime()), l.getDeleted(),
                        l.getFolder() == null ? null : l.getFolder().getExternalId(), l.getColor(), l.getIcon()))
                .toList();
        log.info("查询清单列表 userId={} 返回 {} 条", user.getId(), result.size());
        return result;
    }

    /** 创建清单（folderId 非空时校验分组归属） */
    @Transactional
    public ListDto create(ListDto.ListRequest req) {
        User user = currentUserService.get();
        log.info("创建清单 userId={} name={} folderId={}", user.getId(), req.name(), req.folderId());
        validateFolder(req.folderId(), user.getId());
        String color = ListDto.validateColor(req.color());
        TodoList list = TodoList.builder()
                .user(user)
                .name(req.name().trim())
                .folder(folderRepository.findByExternalIdAndUserExternalId(req.folderId(), user.getId()).orElse(null))
                .color(color)
                .icon(req.icon())
                .deleted(false)
                .build();
        list = listRepository.save(list);
        ListDto dto = toDto(list);
        log.info("创建清单完成 id={} name={}", dto.id(), dto.name());
        return dto;
    }

    /** 更新清单（PUT 覆盖语义：名称/分组/颜色/图标按传入值全量覆盖） */
    @Transactional
    public ListDto rename(String id, ListDto.ListRequest req) {
        User user = currentUserService.get();
        log.info("更新清单 userId={} listId={} name={}", user.getId(), id, req.name());
        TodoList list = getOwned(id);
        list.setName(req.name().trim());
        list.setFolder(req.folderId() == null ? null : folderRepository.findByExternalIdAndUserExternalId(req.folderId(), user.getId()).orElse(null));
        list.setColor(ListDto.validateColor(req.color()));
        list.setIcon(req.icon());
        ListDto dto = toDto(listRepository.save(list));
        log.info("更新清单完成 listId={} name={}", dto.id(), dto.name());
        return dto;
    }

    /** 删除清单（软删除，经同步传播；任务保留但 list 置空） */
    @Transactional
    public void delete(String id) {
        log.info("删除清单(软删除) listId={}", id);
        delete(getOwned(id));
    }

    /** REST 与 sync 共用的清单删除语义。 */
    @Transactional
    public void delete(TodoList list) {
        list.setDeleted(true);
        listRepository.save(list);
        List<TodoTask> tasks = taskRepository.findByUserExternalIdAndListExternalId(list.getUser().getId(), list.getId());
        for (TodoTask task : tasks) {
            task.setList(null);
        }
        taskRepository.saveAll(tasks);
        log.info("删除清单完成 listId={} name={} 解除任务引用 {} 条", list.getId(), list.getName(), tasks.size());
    }

    /** 按用户查找清单，不存在抛 404 */
    private TodoList getOwned(String id) {
        User user = currentUserService.get();
        return listRepository.findByExternalIdAndUserExternalId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("清单不存在: " + id));
    }

    /** 校验分组归属（folderId 为空表示未分组） */
    private void validateFolder(String folderId, String userId) {
        if (folderId == null || folderId.isBlank()) {
            return;
        }
        if (folderRepository.findByExternalIdAndUserExternalId(folderId, userId).isEmpty()) {
            throw new NotFoundException("分组不存在: " + folderId);
        }
    }

    /** 实体转 DTO */
    private ListDto toDto(TodoList l) {
        return new ListDto(l.getId(), l.getName(), toInstant(l.getCreateTime()), toInstant(l.getUpdateTime()), l.getDeleted(),
                l.getFolder() == null ? null : l.getFolder().getExternalId(), l.getColor(), l.getIcon());
    }
}
