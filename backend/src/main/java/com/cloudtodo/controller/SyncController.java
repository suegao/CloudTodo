package com.cloudtodo.controller;

import com.cloudtodo.dto.SyncDtos;
import com.cloudtodo.service.SyncService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 多端同步：拉取变更 / 批量上报（LWW）。
 */
@RestController
@RequestMapping("/api/sync")
@RequiredArgsConstructor
public class SyncController {

    private final SyncService syncService;

    /**
     * 拉取自 since 之后的全部变更（含软删除）。
     * since 为空或 epoch 时全量拉取。返回 serverTime 作为下次拉取的水位线。
     */
    @GetMapping("/changes")
    public SyncDtos.SyncChangesResponse changes(@RequestParam(required = false) String since) {
        return syncService.pull(since);
    }

    /** 批量上报本地变更，冲突项在 conflicts 中返回 */
    @PostMapping("/push")
    public SyncDtos.PushResponse push(@RequestBody SyncDtos.PushRequest req) {
        return syncService.push(req);
    }
}
