package com.cloudtodo.controller;

import com.cloudtodo.dto.TaskBatchRequest;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.entity.Priority;
import com.cloudtodo.service.TodoTaskService;
import io.swagger.v3.oas.annotations.Parameter;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 任务：微软 To Do 智能视图 + 状态操作 + 重复任务。
 */
@Tag(name = "任务管理")
@RestController
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TodoTaskService taskService;

    /**
     * 任务查询（视图语义见 TodoTaskService.listByView）。
     *
     * @param view      myday=我的一天, important=重要, planned=已计划, all=所有, completed=已完成, trash=回收站,
     *                  calendar=日历区间（需 from/to，YYYY-MM-DD，含已完成）
     * @param listId    指定清单（优先于 view）
     * @param tagId     指定标签（与 listId 可同时生效）
     * @param priority  优先级过滤（NONE/LOW/MEDIUM/HIGH）
     * @param q         标题或备注关键字搜索
     * @param completed 覆盖完成状态过滤（默认 false；view=completed 时为 true）
     * @param sort      smart(默认) | due | importance | alpha | created | manual
     * @param from/to   日历区间或普通视图的截止日期范围（闭区间）
     */
    @GetMapping
    public List<TaskDto> list(@Parameter(description = "任务视图：myday=我的一天，important=重要，planned=已计划，all=所有，completed=已完成，trash=回收站，calendar=日历区间。", example = "myday") @RequestParam(required = false) String view,
                              @Parameter(description = "指定清单 id，优先于 view。", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6") @RequestParam(required = false) String listId,
                              @Parameter(description = "指定标签 id，可与 listId 同时生效。", example = "7c9e6679-7425-40de-944b-e07fc1f90ae7") @RequestParam(required = false) String tagId,
                              @Parameter(description = "优先级过滤。", example = "HIGH") @RequestParam(required = false) Priority priority,
                              @Parameter(description = "标题或备注关键字搜索。", example = "会议") @RequestParam(required = false) String q,
                              @Parameter(description = "覆盖完成状态过滤；view=completed 时固定为 true。", example = "true") @RequestParam(required = false) Boolean completed,
                              @Parameter(description = "排序方式：smart=智能（默认），due=截止日期，importance=重要性，alpha=标题，created=创建时间，manual=手动。", example = "due") @RequestParam(required = false) String sort,
                              @Parameter(description = "开始日期（YYYY-MM-DD）；calendar 视图必填，普通视图用于截止日期下界。", example = "2026-12-02") @RequestParam(required = false) String from,
                              @Parameter(description = "结束日期（YYYY-MM-DD）；calendar 视图必填，普通视图用于截止日期上界。", example = "2026-12-31") @RequestParam(required = false) String to) {
        return taskService.listByView(view, listId, tagId, priority, q, completed, sort, from, to);
    }

    /** 快速添加智能语法解析："明天下午3点开会 #工作 @"项目排期" !" */
    @PostMapping("/parse-smart")
    public com.cloudtodo.util.SmartParseUtil.ParsedTask parseSmart(@RequestBody java.util.Map<String, String> body) {
        return taskService.parseSmart(body.getOrDefault("text", ""));
    }

    /** 我的一天“建议”任务（未加入我的一天，但重要或截止已到） */
    @GetMapping("/suggestions")
    public List<TaskDto> suggestions() {
        return taskService.suggestions();
    }

    /** 创建任务（req.id 非空且已存在返回 409；日期字段为宽松字符串） */
    @PostMapping
    public TaskDto create(@Valid @RequestBody TaskDto.TaskRequest req) {
        return taskService.create(req);
    }

    /** 获取任务详情（含步骤与附件数） */
    @GetMapping("/{id}")
    public TaskDto get(@PathVariable String id) {
        return taskService.get(id);
    }

    /** 全量更新任务（PUT 覆盖语义） */
    @PutMapping("/{id}")
    public TaskDto update(@PathVariable String id, @Valid @RequestBody TaskDto.TaskRequest req) {
        return taskService.update(id, req);
    }

    /** 删除任务（软删除，进回收站，经同步传播） */
    @DeleteMapping("/{id}")
    public void delete(@PathVariable String id) {
        taskService.delete(id);
    }

    /** 完成任务（重复任务会自动生成下一次） */
    @PostMapping("/{id}/complete")
    public TaskDto complete(@PathVariable String id) {
        return taskService.complete(id);
    }

    /** 重新打开任务 */
    @PostMapping("/{id}/reopen")
    public TaskDto reopen(@PathVariable String id) {
        return taskService.reopen(id);
    }

    /** 从回收站恢复任务 */
    @PostMapping("/{id}/restore")
    public TaskDto restore(@PathVariable String id) {
        return taskService.restore(id);
    }

    /** 彻底删除任务（不可恢复） */
    @DeleteMapping("/{id}/permanent")
    public void deletePermanent(@PathVariable String id) throws java.io.IOException {
        taskService.deletePermanent(id);
    }

    /** 加入我的一天（默认今天，可用 date 参数指定） */
    @PostMapping("/{id}/my-day")
    public TaskDto addToMyDay(@PathVariable String id, @RequestParam(required = false) String date) {
        return taskService.addToMyDay(id, date);
    }

    /** 移出我的一天 */
    @DeleteMapping("/{id}/my-day")
    public TaskDto removeFromMyDay(@PathVariable String id) {
        return taskService.removeFromMyDay(id);
    }

    /** 手动排序：严格按传入的任务 id 顺序重排 sortOrder，忽略非本人/不存在 id */
    @PutMapping("/reorder")
    public Map<String, Object> reorder(@RequestBody List<String> ids) {
        int count = taskService.reorder(ids);
        return Map.of("ok", true, "count", count);
    }

    /** 批量操作：COMPLETE/REOPEN/DELETE/MOVE/ADD_TAG/REMOVE_TAG/SET_PRIORITY */
    @PostMapping("/batch")
    public Map<String, Object> batch(@Valid @RequestBody TaskBatchRequest req) {
        int count = taskService.batch(req);
        return Map.of("ok", true, "count", count);
    }

    /** 清空已完成任务（软删除） */
    @DeleteMapping("/completed")
    public Map<String, Object> deleteCompleted() {
        int n = taskService.deleteCompleted();
        return Map.of("ok", true, "deleted", n);
    }
}
