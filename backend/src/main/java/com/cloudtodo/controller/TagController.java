package com.cloudtodo.controller;

import com.cloudtodo.dto.TagDto;
import com.cloudtodo.service.TagService;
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
 * 任务标签：跨清单的用户级标签，一个任务可挂多个标签。
 */
@Tag(name = "任务标签")
@RestController
@RequestMapping("/api/tags")
@RequiredArgsConstructor
public class TagController {

    private final TagService tagService;

    /** 当前用户的标签列表（不含已删除） */
    @GetMapping
    public List<TagDto> list() {
        return tagService.listForCurrentUser();
    }

    /** 创建标签（同名返回 409） */
    @PostMapping
    public TagDto create(@Valid @RequestBody TagDto.TagRequest req) {
        return tagService.create(req);
    }

    /** 重命名标签（PUT 覆盖语义，同名返回 409） */
    @PutMapping("/{id}")
    public TagDto rename(@PathVariable String id, @Valid @RequestBody TagDto.TagRequest req) {
        return tagService.rename(id, req);
    }

    /** 删除标签（软删除，任务上的引用保留但不再显示） */
    @DeleteMapping("/{id}")
    public void delete(@PathVariable String id) {
        tagService.delete(id);
    }
}
