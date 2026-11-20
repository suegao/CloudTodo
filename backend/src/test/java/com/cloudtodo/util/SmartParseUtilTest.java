package com.cloudtodo.util;

import com.cloudtodo.entity.RepeatType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 快速添加智能语法解析测试。
 */
class SmartParseUtilTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 20); // 周五

    @Test
    void plainTitleOnly() {
        SmartParseUtil.ParsedTask p = SmartParseUtil.parse("买牛奶和面包", TODAY);
        assertEquals("买牛奶和面包", p.title());
        assertNull(p.dueDate());
        assertNull(p.reminderAt());
        assertFalse(p.important());
        assertEquals("NONE", p.repeatType());
        assertNull(p.listName());
        assertFalse(p.myDay());
    }

    @Test
    void tomorrowWithTimeAndFlags() {
        SmartParseUtil.ParsedTask p = SmartParseUtil.parse("明天下午3点开会 #工作 !", TODAY);
        assertEquals("2026-11-21", p.dueDate());
        assertEquals("2026-11-21T15:00", p.reminderAt());
        assertTrue(p.important());
        assertEquals("工作", p.listName());
        assertEquals("开会", p.title());
    }

    @Test
    void todayAndDayAfter() {
        SmartParseUtil.ParsedTask p1 = SmartParseUtil.parse("今天复习", TODAY);
        assertEquals("2026-11-20", p1.dueDate());
        assertEquals("复习", p1.title());
        SmartParseUtil.ParsedTask p2 = SmartParseUtil.parse("后天体检", TODAY);
        assertEquals("2026-11-22", p2.dueDate());
    }

    @Test
    void nDaysLater() {
        SmartParseUtil.ParsedTask p = SmartParseUtil.parse("3天后复查", TODAY);
        assertEquals("2026-11-23", p.dueDate());
        assertEquals("复查", p.title());
    }

    @Test
    void upcomingWeekday() {
        // 今天是周五(2026-11-20)，"周五" 应指下周五
        SmartParseUtil.ParsedTask p = SmartParseUtil.parse("周五提交周报", TODAY);
        assertEquals("2026-11-27", p.dueDate());
        // "下周三" = 2026-11-25
        SmartParseUtil.ParsedTask p2 = SmartParseUtil.parse("下周三评审", TODAY);
        assertEquals("2026-11-25", p2.dueDate());
    }

    @Test
    void monthDayAndSlashDate() {
        SmartParseUtil.ParsedTask p = SmartParseUtil.parse("11月25日 9:30 面试", TODAY);
        assertEquals("2026-11-25", p.dueDate());
        assertEquals("2026-11-25T09:30", p.reminderAt());
        assertEquals("面试", p.title());

        SmartParseUtil.ParsedTask p2 = SmartParseUtil.parse("12/25 聚会", TODAY);
        assertEquals("2026-12-25", p2.dueDate());

        // 过去的日期顺延到明年
        SmartParseUtil.ParsedTask p3 = SmartParseUtil.parse("1月1日 计划", TODAY);
        assertEquals("2027-01-01", p3.dueDate());
    }

    @Test
    void repeatRules() {
        SmartParseUtil.ParsedTask p = SmartParseUtil.parse("每天8点吃药", TODAY);
        assertEquals(RepeatType.DAILY.name(), p.repeatType());
        // 提醒时间为 08:00；若今天已过则顺延明天（与运行时刻无关）
        assertTrue(p.reminderAt().endsWith("T08:00"), "reminderAt=" + p.reminderAt());
        assertEquals("吃药", p.title());

        // 固定截止日期的提醒不受运行时刻影响
        SmartParseUtil.ParsedTask p2 = SmartParseUtil.parse("11月25日 8:00 复查", TODAY);
        assertEquals("2026-11-25T08:00", p2.reminderAt());

        assertEquals(RepeatType.WEEKLY.name(), SmartParseUtil.parse("每周买菜", TODAY).repeatType());
        assertEquals(RepeatType.MONTHLY.name(), SmartParseUtil.parse("每月还信用卡", TODAY).repeatType());
        assertEquals(RepeatType.YEARLY.name(), SmartParseUtil.parse("每年生日提醒", TODAY).repeatType());
    }

    @Test
    void myDayKeyword() {
        SmartParseUtil.ParsedTask p = SmartParseUtil.parse("我的一天 读30页书", TODAY);
        assertTrue(p.myDay());
        assertEquals("读30页书", p.title());
    }

    @Test
    void passedTimeTodayRollsToTomorrow() {
        // 今晚 23:59 已过（以固定时间测试无法保证），用 0 点必然已过
        SmartParseUtil.ParsedTask p = SmartParseUtil.parse("0点夜宵", TODAY);
        assertEquals(TODAY.plusDays(1).toString() + "T00:00", p.reminderAt());
    }

    @Test
    void emptyInput() {
        SmartParseUtil.ParsedTask p = SmartParseUtil.parse("", TODAY);
        assertEquals("", p.title());
        assertNull(p.dueDate());
    }

    @Test
    void combinedEverything() {
        SmartParseUtil.ParsedTask p = SmartParseUtil.parse("每周三下午2点团队周会 #工作 ! 我的一天", TODAY);
        assertEquals(RepeatType.WEEKLY.name(), p.repeatType());
        assertEquals("工作", p.listName());
        assertTrue(p.important());
        assertTrue(p.myDay());
        assertNotNull(p.dueDate());
        assertNotNull(p.reminderAt());
        assertEquals("团队周会", p.title());
    }
}
