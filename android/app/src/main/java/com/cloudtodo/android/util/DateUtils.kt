package com.cloudtodo.android.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * 日期工具：与后端 ISO 字符串约定保持一致。
 * dueDate / myDayDate: "yyyy-MM-dd"
 * reminderAt / updatedAt / createdAt: "yyyy-MM-ddTHH:mm[:ss]" 或带 Z 的 UTC 时间
 */
object DateUtils {

    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun today(): String = LocalDate.now().format(DATE_FMT)

    /** 设备当前 UTC 时间（ISO-8601，秒级精度足够，字典序可比较） */
    fun nowIso(): String {
        val now = Instant.now()
        return DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
            .withZone(ZoneId.of("UTC"))
            .format(now.truncatedTo(ChronoUnit.SECONDS))
    }

    /** 解析提醒时间为毫秒（本地时区） */
    fun parseReminderMillis(reminderAt: String?): Long? {
        if (reminderAt.isNullOrBlank()) return null
        return try {
            val text = reminderAt.trim()
            val parsed = runCatching {
                if (text.endsWith("Z") || Regex("[+-]\\d{2}:?\\d{2}$").containsMatchIn(text)) {
                    Instant.parse(text).atZone(ZoneId.systemDefault()).toLocalDateTime()
                } else {
                    val localText = text
                    if (localText.length <= 10) {
                        LocalDate.parse(localText).atStartOfDay()
                    } else {
                        if (localText.length == 16) LocalDateTime.parse("$localText:00") else LocalDateTime.parse(localText)
                    }
                }
            }.getOrNull() ?: return null
            parsed.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (e: Exception) {
            null
        }
    }

    /** 重复规则的下一次截止日期（与后端算法一致） */
    fun nextOccurrence(baseDue: LocalDate?, repeatType: String?, interval: Int): LocalDate? {
        val base = baseDue ?: LocalDate.now()
        val step = if (interval <= 0) 1 else interval
        return when (repeatType?.uppercase()) {
            "DAILY" -> base.plusDays(step.toLong())
            "WEEKLY" -> base.plusWeeks(step.toLong())
            "MONTHLY" -> base.plusMonths(step.toLong())
            "YEARLY" -> base.plusYears(step.toLong())
            else -> null
        }
    }

    /** 截止日期展示：今天 / 明天 / 已逾期 / 周几 / M月d日 */
    fun formatDue(due: String?, today: String = today()): String {
        if (due.isNullOrBlank()) return ""
        return when {
            due == today -> "今天"
            due == plusDays(today, 1) -> "明天"
            due < today -> "已逾期"
            else -> {
                val date = runCatching { LocalDate.parse(due) }.getOrNull()
                if (date != null) {
                    val week = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.CHINA)
                    "$week ${date.monthValue}月${date.dayOfMonth}日"
                } else due
            }
        }
    }

    fun isOverdue(due: String?, today: String = today()): Boolean =
        !due.isNullOrBlank() && due < today

    fun isToday(due: String?, today: String = today()): Boolean = due == today

    fun plusDays(dateStr: String, days: Int): String =
        LocalDate.parse(dateStr).plusDays(days.toLong()).format(DATE_FMT)

    /** 提醒时间展示 "09:30" */
    fun formatReminderTime(reminderAt: String?): String {
        if (reminderAt.isNullOrBlank()) return ""
        return reminderAt.substring(11).take(5)
    }

    /** 当前时刻 "HH:mm" */
    fun formatClock(now: java.time.LocalTime = java.time.LocalTime.now()): String =
        String.format("%02d:%02d", now.hour, now.minute)

    /** 本地时间的未来提醒 ISO 字符串（不带 Z，与详情选择器一致）。 */
    fun reminderAfterMinutes(minutes: Long): String =
        LocalDateTime.now().plusMinutes(minutes).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))

    /** 文件大小展示 */
    fun formatFileSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
        else -> String.format("%.1f MB", bytes / 1024.0 / 1024.0)
    }
}
