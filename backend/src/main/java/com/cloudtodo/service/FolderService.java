package com.cloudtodo.service;

import com.cloudtodo.dto.FolderDto;
import com.cloudtodo.entity.Folder;
import com.cloudtodo.entity.TodoList;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.FolderRepository;
import com.cloudtodo.repository.TodoListRepository;
import com.cloudtodo.util.CurrentUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 清单分组（文件夹）服务。
 * 删除分组时，组内清单变为未分组（不删除清单）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FolderService {

    private final FolderRepository folderRepository;
    private final TodoListRepository listRepository;
    private final CurrentUserService currentUserService;

    /** 当前用户的分组列表（排序权重正序） */
    @Transactional(readOnly = true)
    public List<FolderDto> listForCurrentUser() {
        User user = currentUserService.get();
        List<FolderDto> result = folderRepository.findByUserIdAndDeletedFalseOrderBySortOrderAscCreatedAtAsc(user.getId())
                .stream()
                .map(this::toDto)
                .toList();
        log.info("查询分组列表 userId={} 返回 {} 条", user.getId(), result.size());
        return result;
    }

    /** 创建分组 */
    @Transactional
    public FolderDto create(FolderDto.FolderRequest req) {
        User user = currentUserService.get();
        log.info("创建分组 userId={} name={}", user.getId(), req.name());
        Folder folder = Folder.builder()
                .user(user)
                .name(req.name().trim())
                .sortOrder(req.sortOrder())
                .deleted(false)
                .build();
        FolderDto dto = toDto(folderRepository.save(folder));
        log.info("创建分组完成 id={} name={}", dto.id(), dto.name());
        return dto;
    }

    /** 重命名分组（可同时更新排序权重） */
    @Transactional
    public FolderDto rename(String id, FolderDto.FolderRequest req) {
        log.info("重命名分组 id={} name={}", id, req.name());
        Folder folder = getOwned(id);
        folder.setName(req.name().trim());
        if (req.sortOrder() != null) {
            folder.setSortOrder(req.sortOrder());
        }
        FolderDto dto = toDto(folderRepository.save(folder));
        log.info("重命名分组完成 id={} name={}", dto.id(), dto.name());
        return dto;
    }

    /** 删除分组（软删除），组内清单变为未分组 */
    @Transactional
    public void delete(String id) {
        User user = currentUserService.get();
        log.info("删除分组(软删除) userId={} folderId={}", user.getId(), id);
        Folder folder = getOwned(id);
        folder.setDeleted(true);
        folderRepository.save(folder);
        for (TodoList list : listRepository.findByUserIdAndDeletedFalseOrderByUpdatedAtDesc(user.getId())) {
            if (id.equals(list.getFolderId())) {
                list.setFolderId(null);
                listRepository.save(list);
            }
        }
        log.info("删除分组完成 folderId={} name={}", folder.getId(), folder.getName());
    }

    /** 按用户查找分组，不存在抛 404 */
    private Folder getOwned(String id) {
        User user = currentUserService.get();
        return folderRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("分组不存在: " + id));
    }

    /** 实体转 DTO */
    private FolderDto toDto(Folder f) {
        return new FolderDto(f.getId(), f.getName(), f.getSortOrder(), f.isDeleted(),
                f.getCreatedAt(), f.getUpdatedAt());
    }
}
