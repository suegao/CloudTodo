package com.cloudtodo.android.domain.model

import java.time.LocalDate
import java.util.Locale

/** 服务端支持的重复类型；工作日使用 DAILY + repeatWeekdays=1,2,3,4,5。 */
object RepeatRules {
    val SUPPORTED_TYPES = setOf("NONE", "DAILY", "WEEKLY", "MONTHLY", "YEARLY")
    const val WORKDAYS = "1,2,3,4,5"

    data class Rule(
        val type: String,
        val interval: Int,
        val weekdays: String?,
        val dayOfMonth: Int?,
        val until: String?,
        val count: Int?,
        val occurrence: Int?,
    )

    /** 本地写入前严格校验；任一非法值都会抛出，调用方不得落 dirty。 */
    fun validate(
        type: String?,
        interval: Int,
        weekdays: String?,
        dayOfMonth: Int?,
        until: String?,
        count: Int?,
        occurrence: Int?,
    ): Rule {
        val normalizedType = normalizeLegacyType(type)
        require(normalizedType in SUPPORTED_TYPES) { "不支持的重复类型" }
        require(interval >= 1) { "重复间隔必须大于 0" }
        val normalizedWeekdays = validateWeekdays(weekdays)
        require(dayOfMonth == null || dayOfMonth in 1..31) { "repeatDayOfMonth 必须在 1-31 之间" }
        require(count == null || count >= 1) { "repeatCount 必须大于 0" }
        require(occurrence == null || occurrence >= 1) { "repeatOccurrence 必须从 1 开始" }
        val normalizedUntil = until?.takeIf { it.isNotBlank() }?.also {
            runCatching { LocalDate.parse(it) }.getOrElse { throw IllegalArgumentException("repeatUntil 必须是有效日期") }
        }
        val effectiveWeekdays = when {
            normalizedType == "NONE" -> null
            normalizeLegacyType(type) == "DAILY" && type.equals("WEEKDAYS", ignoreCase = true) && normalizedWeekdays == null -> WORKDAYS
            else -> normalizedWeekdays
        }
        return Rule(
            type = normalizedType,
            interval = interval,
            weekdays = effectiveWeekdays,
            dayOfMonth = dayOfMonth.takeIf { normalizedType != "NONE" },
            until = normalizedUntil.takeIf { normalizedType != "NONE" },
            count = count.takeIf { normalizedType != "NONE" },
            occurrence = occurrence,
        )
    }

    /** 远端旧数据/历史 Room 数据宽松规范化，避免同步因旧枚举或脏值崩溃。 */
    fun normalize(
        type: String?,
        interval: Int?,
        weekdays: String?,
        dayOfMonth: Int?,
        until: String?,
        count: Int?,
        occurrence: Int?,
    ): Rule = runCatching {
        validate(type, interval ?: 1, weekdays, dayOfMonth, until, count, occurrence)
    }.getOrElse {
        val normalizedType = normalizeLegacyType(type).takeIf { it in SUPPORTED_TYPES } ?: "NONE"
        Rule(
            type = normalizedType,
            interval = (interval ?: 1).coerceAtLeast(1),
            weekdays = if (normalizedType == "NONE") null else runCatching { validateWeekdays(weekdays) }.getOrNull()
                ?: if (type.equals("WEEKDAYS", ignoreCase = true)) WORKDAYS else null,
            dayOfMonth = dayOfMonth?.takeIf { it in 1..31 && normalizedType != "NONE" },
            until = until?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess && normalizedType != "NONE" },
            count = count?.takeIf { it >= 1 && normalizedType != "NONE" },
            occurrence = occurrence?.takeIf { it >= 1 },
        )
    }

    fun normalizeLegacyType(type: String?): String =
        if (type.equals("WEEKDAYS", ignoreCase = true)) "DAILY" else type?.uppercase(Locale.ROOT) ?: "NONE"

    private fun validateWeekdays(value: String?): String? {
        if (value.isNullOrBlank()) return null
        val days = value.split(",").map { part ->
            val day = part.trim().toIntOrNull() ?: throw IllegalArgumentException("repeatWeekdays 格式不正确")
            require(day in 1..7) { "repeatWeekdays 星期必须在 1-7 之间" }
            day
        }
        return days.distinct().sorted().joinToString(",")
    }
}
