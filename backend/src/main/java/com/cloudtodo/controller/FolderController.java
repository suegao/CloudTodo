package com.cloudtodo.controller;

import com.cloudtodo.dto.FolderDto;
import com.cloudtodo.service.FolderService;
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
 * 清单分组（文件夹）CRUD。
 */
@Tag(name = "清单分组")
@RestController
@RequestMapping("/api/folders")
@RequiredArgsConstructor
public class FolderController {

    private final FolderService folderService;

    /** 当前用户的分组列表 */
    @GetMapping
    public List<FolderDto> list() {
        return folderService.listForCurrentUser();
    }

    /** 创建分组 */
    @PostMapping
    public FolderDto create(@Valid @RequestBody FolderDto.FolderRequest req) {
        return folderService.create(req);
    }

    /** 重命名分组（可同时更新排序权重） */
    @PutMapping("/{id}")
    public FolderDto rename(@PathVariable String id, @Valid @RequestBody FolderDto.FolderRequest req) {
        return folderService.rename(id, req);
    }

    /** 删除分组（软删除，组内清单变为未分组） */
    @DeleteMapping("/{id}")
    public void delete(@PathVariable String id) {
        folderService.delete(id);
    }
}
