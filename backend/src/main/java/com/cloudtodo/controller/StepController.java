package com.cloudtodo.controller;

import com.cloudtodo.dto.StepDto;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.service.TaskStepService;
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
import java.util.Map;

/**
 * 任务步骤（子清单）。
 */
@RestController
@RequiredArgsConstructor
public class StepController {

    private final TaskStepService stepService;

    @GetMapping("/api/tasks/{taskId}/steps")
    public List<StepDto> list(@PathVariable String taskId) {
        return stepService.listForTask(taskId);
    }

    @PostMapping("/api/tasks/{taskId}/steps")
    public StepDto add(@PathVariable String taskId, @Valid @RequestBody StepDto.StepRequest req) {
        return stepService.add(taskId, req);
    }

    @PutMapping("/api/steps/{id}")
    public StepDto update(@PathVariable String id, @Valid @RequestBody StepDto.StepRequest req) {
        return stepService.update(id, req);
    }

    @DeleteMapping("/api/steps/{id}")
    public void delete(@PathVariable String id) {
        stepService.delete(id);
    }
}
