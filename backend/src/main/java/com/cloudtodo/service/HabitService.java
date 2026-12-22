package com.cloudtodo.service;

import com.cloudtodo.dto.HabitCheckinDto;
import com.cloudtodo.dto.HabitDto;
import com.cloudtodo.entity.Habit;
import com.cloudtodo.entity.HabitCheckin;
import com.cloudtodo.entity.User;
import com.cloudtodo.exception.ConflictException;
import com.cloudtodo.exception.NotFoundException;
import com.cloudtodo.repository.HabitCheckinRepository;
import com.cloudtodo.repository.HabitRepository;
import com.cloudtodo.util.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** 每日习惯与打卡服务。 */
@Service
@RequiredArgsConstructor
public class HabitService {

    private final HabitRepository habitRepository;
    private final HabitCheckinRepository checkinRepository;
    private final CurrentUserService currentUserService;
    private final FocusHabitMapper mapper;

    @Transactional(readOnly = true)
    public List<HabitDto> list(boolean includeArchived) {
        User user = currentUserService.get();
        return habitRepository.findByUserExternalIdAndDeletedFalseOrderByCreateTimeAscExternalIdAsc(user.getId())
                .stream()
                .filter(h -> includeArchived || !Boolean.TRUE.equals(h.getArchived()))
                .map(mapper::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public HabitDto get(String id) {
        return mapper.toDto(getOwned(id));
    }

    @Transactional
    public HabitDto create(HabitDto.HabitRequest req) {
        User user = currentUserService.get();
        String id = req.id() == null || req.id().isBlank() ? null : req.id();
        if (id != null && habitRepository.findByExternalId(id).isPresent()) {
            throw new ConflictException("习惯 id 已存在，请改用更新接口: " + id);
        }
        Habit habit = habitRepository.save(Habit.builder()
                .externalId(id)
                .user(user)
                .name(req.name())
                .icon(req.icon())
                .color(req.color())
                .archived(false)
                .deleted(false)
                .build());
        return mapper.toDto(habit);
    }

    @Transactional
    public HabitDto update(String id, HabitDto.HabitUpdateRequest req) {
        Habit habit = getOwned(id);
        habit.setName(req.name());
        habit.setIcon(req.icon());
        habit.setColor(req.color());
        habit.setArchived(req.archived());
        return mapper.toDto(habitRepository.save(habit));
    }

    @Transactional(readOnly = true)
    public List<HabitCheckinDto> listCheckins(String habitId) {
        getOwned(habitId);
        return checkinRepository.findByHabitExternalIdAndDeletedFalseOrderByCheckinDateAsc(habitId)
                .stream().map(mapper::toDto).toList();
    }

    /**
     * 按习惯/日期区间检索未删除打卡（MCP 工具与统计复用）。
     * habitId 为空表示当前用户全部习惯；from/to 为空表示不限区间；completedOnly=true 只返回已打卡的日期。
     */
    @Transactional(readOnly = true)
    public List<HabitCheckinDto> listCheckins(String habitId, LocalDate from, LocalDate to, boolean completedOnly) {
        User user = currentUserService.get();
        if (habitId != null) {
            // 归属校验：不存在或不属于当前用户时直接 404，避免越权读别人的打卡
            getOwned(habitId);
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("日期区间不合法");
        }
        return checkinRepository.searchForUser(user.getIdInternal(), habitId, from, to, completedOnly)
                .stream().map(mapper::toDto).toList();
    }

    /** 幂等设置某一天的打卡状态；同一习惯同一天只保留一条记录。 */
    @Transactional
    public HabitCheckinDto setCheckin(String habitId, LocalDate date, HabitCheckinDto.CheckinRequest req) {
        Habit habit = getOwned(habitId);
        if (date == null) throw new IllegalArgumentException("打卡日期不能为空");
        if (Boolean.TRUE.equals(req.completed()) && Boolean.TRUE.equals(habit.getArchived())) {
            throw new ConflictException("习惯已归档，不能新增打卡");
        }

        HabitCheckin checkin = null;
        if (req.id() != null && !req.id().isBlank()) {
            checkin = checkinRepository.findByExternalId(req.id()).orElse(null);
            if (checkin != null && !checkin.getUser().getIdInternal().equals(habit.getUser().getIdInternal())) {
                throw new NotFoundException("打卡记录不存在: " + req.id());
            }
            if (checkin != null && !checkin.getHabit().getIdInternal().equals(habit.getIdInternal())) {
                throw new ConflictException("打卡记录属于其他习惯");
            }
        }
        if (checkin == null) {
            checkin = checkinRepository.findByHabitExternalIdAndCheckinDate(habitId, date).orElse(null);
            if (checkin != null && req.id() != null && !req.id().isBlank()
                    && !checkin.getId().equals(req.id())) {
                throw new ConflictException("该日期已存在打卡记录: " + date);
            }
        }

        boolean completed = Boolean.TRUE.equals(req.completed());
        if (checkin != null && Boolean.TRUE.equals(checkin.getCompleted()) == completed && !Boolean.TRUE.equals(checkin.getDeleted())) {
            return mapper.toDto(checkin);
        }
        if (checkin == null) {
            String id = req.id() == null || req.id().isBlank()
                    ? deterministicId(habitId, date) : req.id();
            checkin = HabitCheckin.builder()
                    .externalId(id)
                    .user(habit.getUser())
                    .habit(habit)
                    .checkinDate(date)
                    .completed(completed)
                    .checkedAt(completed ? LocalDateTime.now(ZoneOffset.UTC) : null)
                    .deleted(false)
                    .build();
        } else {
            checkin.setCompleted(completed);
            checkin.setCheckedAt(completed ? LocalDateTime.now(ZoneOffset.UTC) : null);
            checkin.setDeleted(false);
        }
        return mapper.toDto(checkinRepository.save(checkin));
    }

    public static String deterministicId(String habitId, LocalDate date) {
        return UUID.nameUUIDFromBytes(("habit:" + habitId + ":" + date).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private Habit getOwned(String id) {
        User user = currentUserService.get();
        return habitRepository.findByExternalIdAndUserExternalId(id, user.getId())
                .filter(h -> !Boolean.TRUE.equals(h.getDeleted()))
                .orElseThrow(() -> new NotFoundException("习惯不存在: " + id));
    }
}
