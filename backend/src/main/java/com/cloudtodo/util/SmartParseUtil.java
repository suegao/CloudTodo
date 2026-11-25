package com.cloudtodo.util;

import com.cloudtodo.entity.RepeatType;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 快速添加智能语法解析（对齐微软 To Do / 滴答清单的快速添加体验）。
 *
 * 支持的语法（可组合，大小写不敏感）：
 *   今天/明天/后天/大后天/N天后      → 截止日期
 *   周五/星期天/下周三               → 截止日期（即将到来的星期几）
 *   11月25日 / 11/25 / 11-25        → 截止日期
 *   9:30 / 9点 / 9点30 / 下午3点    → 任务时间（落在 dueTime；无截止日期时默认今天，已过则顺延明天）
 *   每天/每周/每月/每年              → 重复规则
 *   ! 或 ！                          → 重要
 *   我的一天                         → 加入我的一天
 *   #标签名                          → 任务标签（可多个）
 *   @清单名                          → 移动到指定清单（按名称匹配）
 *
 * 例："明天下午3点开会 #工作 @项目排期 !" → 截止明天、任务时间15:00、标签"工作"、清单"项目排期"、重要（不自动设置提醒）
 */
public final class SmartParseUtil {

    private SmartParseUtil() {
    }

    /** 解析结果（日期/时间为 ISO 字符串，可直接交给 TaskDto.TaskRequest） */
    public record ParsedTask(
            /** 剔除语法标记后的任务标题 */
            String title,
            /** 截止日期（YYYY-MM-DD），null = 未识别 */
            String dueDate,
            /** 任务开始时间（HH:mm），null = 全天 */
            String dueTime,
            /** 提醒时间（当前语法不自动生成，恒为 null） */
            String reminderAt,
            /** 是否命中 "!" 重要标记 */
            boolean important,
            /** 重复类型（RepeatType 名称） */
            String repeatType,
            /** 重复间隔（当前固定为 1） */
            Integer repeatInterval,
            /** "@清单名" 命中的清单名称，null = 未指定 */
            String listName,
            /** "#标签名" 命中的标签名称列表（可多个），空列表 = 未指定 */
            java.util.List<String> tagNames,
            /** 是否命中"我的一天" */
            boolean myDay
    ) {
    }

    private static final Pattern P_TODAY = Pattern.compile("今天|今日");
    private static final Pattern P_TOMORROW = Pattern.compile("明天|明日");
    private static final Pattern P_DAY_AFTER = Pattern.compile("后天");
    private static final Pattern P_DAY3 = Pattern.compile("大后天");
    private static final Pattern P_NDAYS = Pattern.compile("(\\d+)\\s*天[后之過过]");
    private static final Pattern P_NEXT_WEEK = Pattern.compile("下+个?周([一二三四五六日天7])");
    private static final Pattern P_WEEKDAY = Pattern.compile("(?<![下本这每])个?周([一二三四五六日天7])|星期([一二三四五六日天7])");
    // 组合语法：每周三 / 每月5号 → 重复 + 截止
    private static final Pattern P_WEEKLY_WEEKDAY = Pattern.compile("每(?:个)?周([一二三四五六日天7])");
    private static final Pattern P_MONTHLY_DAY = Pattern.compile("每(?:个)?月(\\d{1,2})\\s*[号日]");
    private static final Pattern P_MD = Pattern.compile("(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*[日号]");
    private static final Pattern P_SLASH = Pattern.compile("(?<![\\d/])(\\d{1,2})[/\\-](\\d{1,2})(?![\\d/\\-])");
    private static final Pattern P_TIME = Pattern.compile("(\\d{1,2})\\s*[::：]\\s*(\\d{1,2})|(上午|早上|中午|下午|晚上|傍晚)?\\s*(\\d{1,2})\\s*[点點时時](\\d{1,2})?\\s*分?");
    private static final Pattern P_DAILY = Pattern.compile("每天|每日");
    private static final Pattern P_WEEKLY = Pattern.compile("每周|每星期");
    private static final Pattern P_MONTHLY = Pattern.compile("每月|每个月");
    private static final Pattern P_YEARLY = Pattern.compile("每年");
    private static final Pattern P_IMPORTANT = Pattern.compile("[!！]");
    private static final Pattern P_MYDAY = Pattern.compile("我的一天");
    /** 清单：@清单名 */
    private static final Pattern P_LIST = Pattern.compile("@([^@\\s]+)");
    /** 标签：#标签名（一个任务可挂多个标签） */
    private static final Pattern P_TAG = Pattern.compile("#([^#\\s]+)");

    /** 解析快速添加文本（以当天为基准日；测试请用带 today 参数的重载固定日期） */
    public static ParsedTask parse(String input) {
        return parse(input, LocalDate.now());
    }

    /**
     * 解析快速添加文本（语法规格见类注释），按 重复→旗标→清单→日期→时间 顺序提取并从标题中剔除。
     *
     * @param input 用户输入的原始文本
     * @param today 基准日（相对日期"明天"等以此计算）
     */
    public static ParsedTask parse(String input, LocalDate today) {
        if (input == null || input.isBlank()) {
            return new ParsedTask("", null, null, null, false, "NONE", 1, null, List.of(), false);
        }
        String text = input.trim();
        LocalDate due = null;
        boolean important = false;
        boolean myDay = false;
        String listName = null;
        List<String> tagNames = new ArrayList<>();
        RepeatType repeat = RepeatType.NONE;

        // ---- 重复 ----
        Matcher m;
        // 组合语法优先：每周三 / 每月5号
        if ((m = find(P_WEEKLY_WEEKDAY, text)) != null) {
            repeat = RepeatType.WEEKLY;
            int target = weekdayIndex(m.group(1));
            LocalDate candidate = today.with(java.time.DayOfWeek.of(target));
            if (!candidate.isAfter(today)) candidate = candidate.plusWeeks(1);
            due = candidate;
            text = remove(text, m);
        } else if ((m = find(P_MONTHLY_DAY, text)) != null) {
            repeat = RepeatType.MONTHLY;
            due = nextDayOfMonth(today, Integer.parseInt(m.group(1)));
            text = remove(text, m);
        }
        else if ((m = find(P_DAILY, text)) != null) { repeat = RepeatType.DAILY; text = remove(text, m); }
        else if ((m = find(P_WEEKLY, text)) != null) { repeat = RepeatType.WEEKLY; text = remove(text, m); }
        else if ((m = find(P_MONTHLY, text)) != null) { repeat = RepeatType.MONTHLY; text = remove(text, m); }
        else if ((m = find(P_YEARLY, text)) != null) { repeat = RepeatType.YEARLY; text = remove(text, m); }

        // ---- 旗标 / 我的一天 ----
        if ((m = find(P_IMPORTANT, text)) != null) { important = true; text = remove(text, m); }
        if ((m = find(P_MYDAY, text)) != null) { myDay = true; text = remove(text, m); }

        // ---- 标签 #标签名（可多个） ----
        Matcher tagMatcher = P_TAG.matcher(text);
        while (tagMatcher.find()) {
            String name = tagMatcher.group(1).trim();
            if (!name.isEmpty() && !tagNames.contains(name)) {
                tagNames.add(name);
            }
        }
        text = removeAll(text, P_TAG);

        // ---- 清单 @清单名 ----
        if ((m = find(P_LIST, text)) != null) {
            listName = m.group(1).trim();
            text = remove(text, m);
        }

        // ---- 截止日期 ----
        if ((m = find(P_TODAY, text)) != null) { due = today; text = remove(text, m); }
        else if ((m = find(P_TOMORROW, text)) != null) { due = today.plusDays(1); text = remove(text, m); }
        else if ((m = find(P_DAY_AFTER, text)) != null) { due = today.plusDays(2); text = remove(text, m); }
        else if ((m = find(P_DAY3, text)) != null) { due = today.plusDays(3); text = remove(text, m); }
        else if ((m = find(P_NDAYS, text)) != null) {
            int n = Integer.parseInt(m.group(1));
            due = today.plusDays(Math.max(1, Math.min(n, 3650)));
            text = remove(text, m);
        }
        else if ((m = find(P_NEXT_WEEK, text)) != null) {
            int target = weekdayIndex(m.group(1));
            due = today.plusWeeks(1).with(java.time.DayOfWeek.of(target));
            text = remove(text, m);
        }
        else if ((m = find(P_WEEKDAY, text)) != null) {
            int target = weekdayIndex(m.group(1) != null ? m.group(1) : m.group(2));
            LocalDate candidate = today.with(java.time.DayOfWeek.of(target));
            if (!candidate.isAfter(today)) candidate = candidate.plusWeeks(1);
            due = candidate;
            text = remove(text, m);
        }
        else if ((m = find(P_MD, text)) != null) {
            due = resolveMonthDay(today, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
            text = remove(text, m);
        }
        else if ((m = find(P_SLASH, text)) != null) {
            due = resolveMonthDay(today, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
            text = remove(text, m);
        }

        // ---- 任务时间（落入 dueTime；不自动设置提醒，提醒在详情面板单独设置） ----
        String dueTime = null;
        if ((m = find(P_TIME, text)) != null) {
            int hour;
            int minute;
            if (m.group(1) != null) {
                hour = Integer.parseInt(m.group(1));
                minute = Integer.parseInt(m.group(2));
            } else {
                hour = Integer.parseInt(m.group(4));
                minute = m.group(5) != null ? Integer.parseInt(m.group(5)) : 0;
                String meridian = m.group(3);
                if (meridian != null && (meridian.contains("下午") || meridian.contains("晚上") || meridian.contains("傍晚"))) {
                    if (hour < 12) hour += 12;
                } else if (meridian != null && (meridian.contains("上午") || meridian.contains("早上")) && hour == 12) {
                    hour = 0;
                }
            }
            hour = Math.min(hour, 23);
            minute = Math.min(minute, 59);
            LocalDate base = due != null ? due : today;
            // 今天且时间已过则顺延到明天（任务时间不应指向过去）
            if (due == null && java.time.LocalDateTime.of(base, LocalTime.of(hour, minute))
                    .isBefore(java.time.LocalDateTime.now())) {
                base = base.plusDays(1);
            }
            if (due == null) {
                due = base;
            }
            dueTime = LocalTime.of(hour, minute).format(DateTimeFormatter.ofPattern("HH:mm"));
            text = remove(text, m);
        }

        // ---- 标题清理 ----
        String title = text.replaceAll("\\s+", " ").trim();
        title = title.replaceAll("^[,，。.、;；:：\\-\\s]+", "").replaceAll("[,，。.、;；:：\\-\\s]+$", "");

        return new ParsedTask(
                title,
                due == null ? null : due.format(DateTimeFormatter.ISO_LOCAL_DATE),
                dueTime,
                null,
                important,
                repeat.name(),
                repeat == RepeatType.NONE ? 1 : 1,
                listName,
                List.copyOf(tagNames),
                myDay);
    }

    /** 在文本中查找第一个匹配，无匹配返回 null */
    private static Matcher find(Pattern p, String text) {
        Matcher m = p.matcher(text);
        return m.find() ? m : null;
    }

    /** 从标题中剔除命中的语法片段（以空格占位，避免单词粘连） */
    private static String remove(String text, Matcher m) {
        return text.substring(0, m.start()) + " " + text.substring(m.end());
    }

    /** 从标题中剔除某个模式的所有匹配（用于可重复出现的语法，如多个 #标签） */
    private static String removeAll(String text, Pattern p) {
        return p.matcher(text).replaceAll(" ").replaceAll("\\s+", " ").trim();
    }

    /** 中文星期字转 DayOfWeek 序号（1=周一 … 7=周日，兼容数字写法） */
    private static int weekdayIndex(String s) {
        return switch (s) {
            case "一", "1" -> 1;
            case "二", "2" -> 2;
            case "三", "3" -> 3;
            case "四", "4" -> 4;
            case "五", "5" -> 5;
            case "六", "6" -> 6;
            default -> 7; // 日/天/7
        };
    }

    /** 解析"月日"为未来最近的日期（今年已过顺延明年；非法月日回退 today） */
    private static LocalDate resolveMonthDay(LocalDate today, int month, int day) {
        int y = today.getYear();
        LocalDate candidate;
        try {
            candidate = LocalDate.of(y, month, day);
        } catch (Exception e) {
            return today;
        }
        if (candidate.isBefore(today)) {
            candidate = LocalDate.of(y + 1, month, day);
        }
        return candidate;
    }

    /** 下一个指定的“月内日”（本月已过则下月） */
    private static LocalDate nextDayOfMonth(LocalDate today, int dayOfMonth) {
        int dom = Math.max(1, Math.min(dayOfMonth, 28));
        LocalDate candidate;
        try {
            candidate = today.withDayOfMonth(dom);
        } catch (Exception e) {
            candidate = today;
        }
        if (candidate.isBefore(today)) {
            candidate = today.plusMonths(1).withDayOfMonth(dom);
        }
        return candidate;
    }

    /** 供测试/展示：简要描述解析结果 */
    public static String describe(ParsedTask p) {
        StringBuilder sb = new StringBuilder();
        if (p.dueDate() != null) sb.append("截止 ").append(p.dueDate()).append(" ");
        if (p.dueTime() != null) sb.append("时间 ").append(p.dueTime()).append(" ");
        if (p.reminderAt() != null) sb.append("提醒 ").append(p.reminderAt()).append(" ");
        if (p.important()) sb.append("重要 ");
        if (p.myDay()) sb.append("我的一天 ");
if (!"NONE".equals(p.repeatType())) sb.append("重复 ").append(p.repeatType()).append(" ");
        if (p.listName() != null) sb.append("清单 ").append(p.listName).append(" ");
        if (p.tagNames() != null && !p.tagNames().isEmpty()) {
            sb.append("标签 ").append(p.tagNames().stream().map(n -> "#" + n).toList()).append(" ");
        }
        return sb.toString().trim();
    }
}
