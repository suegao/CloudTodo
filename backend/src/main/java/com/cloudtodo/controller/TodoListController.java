package com.cloudtodo.controller;

import com.cloudtodo.dto.ListDto;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.service.TodoListService;
import com.cloudtodo.service.TodoTaskService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 任务清单 CRUD。
 */
@RestController
@RequestMapping("/api/lists")
@RequiredArgsConstructor
public class TodoListController {

    private final TodoListService listService;
    private final TodoTaskService taskService;

    @GetMapping
    public List<ListDto> list() {
        return listService.listForCurrentUser();
    }

    @PostMapping
    public ListDto create(@Valid @RequestBody ListDto.ListRequest req) {
        return listService.create(req);
    }

    @PutMapping("/{id}")
    public ListDto rename(@PathVariable String id, @Valid @RequestBody ListDto.ListRequest req) {
        return listService.rename(id, req);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable String id) {
        listService.delete(id);
    }

    /** 清单下的任务 */
    @GetMapping("/{id}/tasks")
    public List<TaskDto> tasks(@PathVariable String id) {
        return taskService.findForView(id, false, false, false, false, null);
    }
}
