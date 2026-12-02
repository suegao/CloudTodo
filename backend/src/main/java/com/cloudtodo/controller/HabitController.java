package com.cloudtodo.controller;

import com.cloudtodo.dto.HabitCheckinDto;
import com.cloudtodo.dto.HabitDto;
import com.cloudtodo.service.HabitService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** 每日习惯与打卡。 */
@Tag(name = "习惯打卡")
@RestController
@RequestMapping("/api/habits")
@RequiredArgsConstructor
public class HabitController {

    private final HabitService habitService;

    @GetMapping
    public List<HabitDto> list(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return habitService.list(includeArchived);
    }

    @PostMapping
    public HabitDto create(@Valid @RequestBody HabitDto.HabitRequest req) {
        return habitService.create(req);
    }

    @GetMapping("/{id}")
    public HabitDto get(@PathVariable String id) {
        return habitService.get(id);
    }

    @PutMapping("/{id}")
    public HabitDto update(@PathVariable String id, @Valid @RequestBody HabitDto.HabitUpdateRequest req) {
        return habitService.update(id, req);
    }

    @GetMapping("/{id}/checkins")
    public List<HabitCheckinDto> checkins(@PathVariable String id) {
        return habitService.listCheckins(id);
    }

    @PutMapping("/{id}/checkins/{date}")
    public HabitCheckinDto setCheckin(@PathVariable String id,
                                      @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                      @Valid @RequestBody HabitCheckinDto.CheckinRequest req) {
        return habitService.setCheckin(id, date, req);
    }
}
