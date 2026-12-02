package com.cloudtodo.controller;

import com.cloudtodo.dto.FocusSessionDto;
import com.cloudtodo.service.FocusSessionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** 已结束的专注记录。 */
@Tag(name = "专注记录")
@RestController
@RequestMapping("/api/focus/sessions")
@RequiredArgsConstructor
public class FocusSessionController {

    private final FocusSessionService focusSessionService;

    @GetMapping
    public List<FocusSessionDto> list(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String taskId) {
        return focusSessionService.list(from, to, taskId);
    }

    @PostMapping
    public FocusSessionDto create(@Valid @RequestBody FocusSessionDto.FocusSessionRequest req) {
        return focusSessionService.create(req);
    }
}
