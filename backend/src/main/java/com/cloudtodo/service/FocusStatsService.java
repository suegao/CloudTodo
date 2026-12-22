package com.cloudtodo.service;

import com.cloudtodo.dto.FocusSummaryDto;
import com.cloudtodo.entity.FocusSession;
import com.cloudtodo.entity.FocusStatus;
import com.cloudtodo.entity.User;
import com.cloudtodo.repository.FocusSessionRepository;
import com.cloudtodo.util.CurrentUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 专注统计聚合。
 * <p>活动计时器只在客户端本地运行，服务端只有已结束记录，因此这里全部按 focusDate 聚合。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FocusStatsService {

    /** 单次统计最多覆盖 90 天，避免一次查询把几年数据全拉出来。 */
    private static final int MAX_DAYS = 90;

    private final FocusSessionRepository sessionRepository;
    private final CurrentUserService currentUserService;

    /**
     * 汇总今日与近 N 天专注数据。
     *
     * @param days    统计天数（1–90，默认 7）；包含 endDate 当天
     * @param endDate 统计截止日（含）；为空取服务器当天
     */
    @Transactional(readOnly = true)
    public FocusSummaryDto summary(Integer days, LocalDate endDate) {
        int rangeDays = days == null ? 7 : days;
        if (rangeDays < 1 || rangeDays > MAX_DAYS) {
            throw new IllegalArgumentException("统计天数需在 1–" + MAX_DAYS + " 之间");
        }
        LocalDate end = endDate == null ? LocalDate.now() : endDate;
        LocalDate start = end.minusDays(rangeDays - 1L);
        User user = currentUserService.get();

        List<FocusSession> rangeSessions = sessionRepository.findForUser(user.getIdInternal(), start, end, null);
        // 今日不在区间内时单独查一次，保证「今日专注」始终是真正的今天
        LocalDate today = LocalDate.now();
        List<FocusSession> todaySessions = (today.isBefore(start) || today.isAfter(end))
                ? sessionRepository.findForUser(user.getIdInternal(), today, today, null)
                : rangeSessions.stream().filter(s -> today.equals(s.getFocusDate())).toList();

        Map<LocalDate, int[]> byDate = new LinkedHashMap<>();
        for (LocalDate cursor = start; !cursor.isAfter(end); cursor = cursor.plusDays(1)) {
            byDate.put(cursor, new int[2]); // [0]=实际秒数, [1]=完成番茄数
        }
        for (FocusSession session : rangeSessions) {
            int[] slot = byDate.get(session.getFocusDate());
            if (slot == null) {
                continue; // 区间外的脏数据直接忽略
            }
            slot[0] += Math.max(0, session.getActualDurationSeconds());
            if (session.getFocusStatus() == FocusStatus.COMPLETED) {
                slot[1] += 1;
            }
        }

        List<FocusSummaryDto.DailyStat> daily = new ArrayList<>(byDate.size());
        int rangeMinutes = 0;
        int rangeCompleted = 0;
        for (Map.Entry<LocalDate, int[]> entry : byDate.entrySet()) {
            int minutes = toMinutes(entry.getValue()[0]);
            int completed = entry.getValue()[1];
            rangeMinutes += minutes;
            rangeCompleted += completed;
            daily.add(new FocusSummaryDto.DailyStat(entry.getKey(), minutes, completed));
        }

        int todaySeconds = todaySessions.stream().mapToInt(s -> Math.max(0, s.getActualDurationSeconds())).sum();
        int todayCompleted = (int) todaySessions.stream()
                .filter(s -> s.getFocusStatus() == FocusStatus.COMPLETED)
                .count();
        log.info("专注统计 userId={} {}~{} days={} rangeMinutes={} todayMinutes={}",
                user.getId(), start, end, rangeDays, rangeMinutes, toMinutes(todaySeconds));
        return new FocusSummaryDto(end, rangeDays, toMinutes(todaySeconds), todayCompleted,
                rangeMinutes, rangeCompleted, daily);
    }

    /** 秒 → 分钟（向下取整），与客户端展示口径保持一致。 */
    private static int toMinutes(int seconds) {
        return seconds / 60;
    }
}
