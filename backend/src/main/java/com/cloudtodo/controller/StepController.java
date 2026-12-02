package com.cloudtodo.controller;

import com.cloudtodo.dto.StepDto;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.service.TaskStepService;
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
import java.util.Map;

/**
 * 任务步骤（子清单）。
 */
@Tag(name = "任务步骤")
@RestController
@RequiredArgsConstructor
public class StepController {

    private final TaskStepService stepService;

    /** 任务的步骤列表 */
    @GetMapping("/api/tasks/{taskId}/steps")
    public List<StepDto> list(@PathVariable String taskId) {
        return stepService.listForTask(taskId);
    }

    /** 给任务新增步骤 */
    @PostMapping("/api/tasks/{taskId}/steps")
    public StepDto add(@PathVariable String taskId, @Valid @RequestBody StepDto.StepRequest req) {
        return stepService.add(taskId, req);
    }

    /** 更新步骤 */
    @PutMapping("/api/steps/{id}")
    public StepDto update(@PathVariable String id, @Valid @RequestBody StepDto.StepRequest req) {
        return stepService.update(id, req);
    }

    /** 删除步骤（软删除） */
    @DeleteMapping("/api/steps/{id}")
    public void delete(@PathVariable String id) {
        stepService.delete(id);
    }
}
