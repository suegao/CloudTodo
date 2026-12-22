package com.cloudtodo.service;

import com.cloudtodo.dto.FocusSessionDto;
import com.cloudtodo.dto.HabitCheckinDto;
import com.cloudtodo.dto.HabitDto;
import com.cloudtodo.entity.FocusSession;
import com.cloudtodo.entity.Habit;
import com.cloudtodo.entity.HabitCheckin;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** 习惯/专注实体到 DTO 的映射。 */
@Component
@RequiredArgsConstructor
public class FocusHabitMapper {

    private static Instant toInstant(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    public HabitDto toDto(Habit habit) {
        return new HabitDto(habit.getId(), habit.getName(), habit.getIcon(), habit.getColor(),
                Boolean.TRUE.equals(habit.getArchived()), Boolean.TRUE.equals(habit.getDeleted()),
                toInstant(habit.getCreateTime()), toInstant(habit.getUpdateTime()));
    }

    public HabitCheckinDto toDto(HabitCheckin checkin) {
        return new HabitCheckinDto(checkin.getId(), checkin.getHabit().getId(), checkin.getCheckinDate(),
                Boolean.TRUE.equals(checkin.getCompleted()), toInstant(checkin.getCheckedAt()),
                Boolean.TRUE.equals(checkin.getDeleted()), toInstant(checkin.getCreateTime()),
                toInstant(checkin.getUpdateTime()));
    }

    public FocusSessionDto toDto(FocusSession session) {
        return new FocusSessionDto(session.getId(), session.getTask() == null ? null : session.getTask().getId(),
                session.getTaskTitle(), session.getFocusDate(), toInstant(session.getStartedAt()),
                toInstant(session.getEndedAt()), session.getPlannedDurationSeconds(),
                session.getActualDurationSeconds(), session.getFocusStatus(), Boolean.TRUE.equals(session.getDeleted()),
                toInstant(session.getCreateTime()), toInstant(session.getUpdateTime()));
    }
}
