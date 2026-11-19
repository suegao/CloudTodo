package com.cloudtodo.service;

import com.cloudtodo.dto.ListDto;
import com.cloudtodo.entity.TodoList;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.TodoListRepository;
import com.cloudtodo.util.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 任务清单服务（增删改查，按当前登录用户隔离）。
 */
@Service
@RequiredArgsConstructor
public class TodoListService {

    private final TodoListRepository listRepository;
    private final CurrentUserService currentUserService;

    @Transactional(readOnly = true)
    public List<ListDto> listForCurrentUser() {
        User user = currentUserService.get();
        return listRepository.findByUserIdAndDeletedFalseOrderByUpdatedAtDesc(user.getId())
                .stream()
                .map(l -> new ListDto(l.getId(), l.getName(), l.getCreatedAt(), l.getUpdatedAt(), l.isDeleted()))
                .toList();
    }

    @Transactional
    public ListDto create(ListDto.ListRequest req) {
        User user = currentUserService.get();
        TodoList list = TodoList.builder()
                .user(user)
                .name(req.name().trim())
                .deleted(false)
                .build();
        list = listRepository.save(list);
        return toDto(list);
    }

    @Transactional
    public ListDto rename(String id, ListDto.ListRequest req) {
        TodoList list = getOwned(id);
        list.setName(req.name().trim());
        return toDto(listRepository.save(list));
    }

    @Transactional
    public void delete(String id) {
        TodoList list = getOwned(id);
        list.setDeleted(true);
        listRepository.save(list);
    }

    private TodoList getOwned(String id) {
        User user = currentUserService.get();
        return listRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new NotFoundException("清单不存在: " + id));
    }

    private ListDto toDto(TodoList l) {
        return new ListDto(l.getId(), l.getName(), l.getCreatedAt(), l.getUpdatedAt(), l.isDeleted());
    }
}
