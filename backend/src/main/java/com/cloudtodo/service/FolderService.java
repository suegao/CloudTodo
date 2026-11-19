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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 清单分组（文件夹）服务。
 * 删除分组时，组内清单变为未分组（不删除清单）。
 */
@Service
@RequiredArgsConstructor
public class FolderService {

    private final FolderRepository folderRepository;
    private final TodoListRepository listRepository;
    private final CurrentUserService currentUserService;

    @Transactional(readOnly = true)
    public List<FolderDto> listForCurrentUser() {
        User user = currentUserService.get();
        return folderRepository.findByUserIdAndDeletedFalseOrderBySortOrderAscCreatedAtAsc(user.getId())
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public FolderDto create(FolderDto.FolderRequest req) {
        User user = currentUserService.get();
        Folder folder = Folder.builder()
                .user(user)
                .name(req.name().trim())
                .sortOrder(req.sortOrder())
                .deleted(false)
                .build();
        return toDto(folderRepository.save(folder));
    }

    @Transactional
    public FolderDto rename(String id, FolderDto.FolderRequest req) {
        Folder folder = getOwned(id);
        folder.setName(req.name().trim());
        if (req.sortOrder() != null) {
            folder.setSortOrder(req.sortOrder());
        }
        return toDto(folderRepository.save(folder));
    }

    /** 删除分组（软删除），组内清单变为未分组 */
    @Transactional
    public void delete(String id) {
        User user = currentUserService.get();
        Folder folder = getOwned(id);
        folder.setDeleted(true);
        folderRepository.save(folder);
        for (TodoList list : listRepository.findByUserIdAndDeletedFalseOrderByUpdatedAtDesc(user.getId())) {
            if (id.equals(list.getFolderId())) {
                list.setFolderId(null);
                listRepository.save(list);
            }
        }
    }

    private Folder getOwned(String id) {
        User user = currentUserService.get();
        return folderRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("分组不存在: " + id));
    }

    private FolderDto toDto(Folder f) {
        return new FolderDto(f.getId(), f.getName(), f.getSortOrder(), f.isDeleted(),
                f.getCreatedAt(), f.getUpdatedAt());
    }
}
