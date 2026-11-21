package com.cloudtodo.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

/**
 * 宽松日期解析工具：兼容 "2026-11-19"、"2026-11-19T09:00"、"2026-11-19T09:00:00Z" 等格式。
 */
public final class DateUtil {

    private DateUtil() {
    }

    /** 解析日期：兼容带时间后缀/超长串，非法值抛 IllegalArgumentException */
    public static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.trim();
        int t = v.indexOf('T');
        if (t > 0) {
            v = v.substring(0, t);
        }
        if (v.length() > 10) {
            v = v.substring(0, 10);
        }
        try {
            return LocalDate.parse(v);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("日期格式不正确: " + value);
        }
    }

    /** 解析日期时间：纯日期取当天零点，容忍时区后缀与秒位缺失，非法值抛异常 */
    public static LocalDateTime parseDateTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.trim();
        try {
            if (v.length() <= 10) {
                return LocalDate.parse(v).atStartOfDay();
            }
            // 去掉时区后缀（提醒时间按本地时间处理）
            v = v.replace("Z", "").replaceAll("[+-]\\d{2}:?\\d{2}$", "");
            if (v.length() == 16) {
                v = v + ":00";
            }
            return LocalDateTime.parse(v);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("日期时间格式不正确: " + value);
        }
    }

    /** 解析时间字符串（宽松接受 "HH:mm" / "HH:mm:ss"），null/空白返回 null */
    public static LocalTime parseTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.trim();
        try {
            if (v.length() == 5) {
                v = v + ":00";
            }
            return LocalTime.parse(v);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("时间格式不正确: " + value);
        }
    }

    /** 同步起点：null/epoch 视为全量拉取 */
    public static Instant parseSince(String value) {
        if (value == null || value.isBlank() || "0".equals(value) || "epoch".equalsIgnoreCase(value)) {
            return Instant.EPOCH;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            return Instant.EPOCH;
        }
    }
}
