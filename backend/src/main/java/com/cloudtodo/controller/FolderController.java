package com.cloudtodo.controller;

import com.cloudtodo.dto.FolderDto;
import com.cloudtodo.service.FolderService;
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
@RestController
@RequestMapping("/api/folders")
@RequiredArgsConstructor
public class FolderController {

    private final FolderService folderService;

    @GetMapping
    public List<FolderDto> list() {
        return folderService.listForCurrentUser();
    }

    @PostMapping
    public FolderDto create(@Valid @RequestBody FolderDto.FolderRequest req) {
        return folderService.create(req);
    }

    @PutMapping("/{id}")
    public FolderDto rename(@PathVariable String id, @Valid @RequestBody FolderDto.FolderRequest req) {
        return folderService.rename(id, req);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable String id) {
        folderService.delete(id);
    }
}
