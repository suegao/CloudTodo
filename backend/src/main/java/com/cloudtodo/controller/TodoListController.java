package com.cloudtodo.controller;

import com.cloudtodo.dto.ListDto;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.service.TodoListService;
import com.cloudtodo.service.TodoTaskService;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "任务清单")
@RestController
@RequestMapping("/api/lists")
@RequiredArgsConstructor
public class TodoListController {

    private final TodoListService listService;
    private final TodoTaskService taskService;

    /** 当前用户的清单列表 */
    @GetMapping
    public List<ListDto> list() {
        return listService.listForCurrentUser();
    }

    /** 创建清单（folderId 非空时校验分组归属） */
    @PostMapping
    public ListDto create(@Valid @RequestBody ListDto.ListRequest req) {
        return listService.create(req);
    }

    /** 更新清单（PUT 覆盖语义：名称/分组/颜色/图标全量覆盖） */
    @PutMapping("/{id}")
    public ListDto rename(@PathVariable String id, @Valid @RequestBody ListDto.ListRequest req) {
        return listService.rename(id, req);
    }

    /** 删除清单（软删除，经同步传播） */
    @DeleteMapping("/{id}")
    public void delete(@PathVariable String id) {
        listService.delete(id);
    }

    /** 清单下的任务 */
    @GetMapping("/{id}/tasks")
    public List<TaskDto> tasks(@PathVariable String id) {
        return taskService.findForView(id, null, false, false, false, false, null);
    }
}
