package com.cloudtodo.android.util

import com.cloudtodo.android.data.remote.dto.SmartParseDto
import com.cloudtodo.android.data.remote.dto.SmartTokenDto
import com.cloudtodo.android.domain.model.RepeatRules
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate

/** 离线智能语法解析；同时生成可取消的 tokens，兼容服务端旧返回。 */
object SmartParser {
    private data class Match(val type: String, val raw: String, val start: Int, val end: Int, val label: String, val value: Any)

    fun parse(text: String): SmartParseDto {
        val matches = mutableListOf<Match>()
        fun collect(pattern: String, type: String, label: (String, List<String>) -> String, value: (List<String>) -> Any) {
            Regex(pattern).findAll(text).forEach { m ->
                matches += Match(type, m.value, m.range.first, m.range.last + 1, label(m.value, m.groupValues), value(m.groupValues))
            }
        }
        collect("#([^#\\s]+)", "TAG", { _, g -> "标签「${g[1]}」" }, { it[1] })
        collect("@([^@\\s]+)", "LIST", { _, g -> "清单「${g[1]}」" }, { it[1] })
        collect("[!！]", "IMPORTANT", { raw, _ -> "星标" }, { true })
        collect("我的一天", "MY_DAY", { raw, _ -> "我的一天" }, { true })
        collect("每周[一二三四五六日天1-7，,、]*|工作日|每周末", "REPEAT", { raw, _ -> raw }, { raw ->
            when {
                raw.joinToString("") == "工作日" -> "DAILY"
                else -> "WEEKLY"
            }
        })
        collect("大后天|后天|明天|今天|(?:周|星期)[一二三四五六日天1-7]", "DATE", { raw, _ -> raw }, { raw -> dateValue(raw.joinToString("")) })
        collect("(?:上午|早上|中午|下午|晚上|傍晚)?\\s*\\d{1,2}\\s*[点:：]\\s*(半|\\d{1,2})?", "TIME", { raw, _ -> timeValue(raw) }, { raw -> timeValue(raw.joinToString("")) })

        val accepted = mutableListOf<Match>()
        matches.sortedWith(compareBy<Match> { it.start }.thenByDescending { it.end }).forEach { match ->
            if (accepted.none { it.start < match.end && match.start < it.end }) accepted += match
        }
        val cleaned = StringBuilder(text)
        accepted.sortedByDescending { it.start }.forEach { m ->
            for (i in m.start until m.end) cleaned.setCharAt(i, ' ')
        }
        var repeatType: String? = null
        var repeatWeekdays: String? = null
        accepted.filter { it.type == "REPEAT" }.forEach { m ->
            repeatType = m.value as String
            if (m.raw == "工作日") repeatWeekdays = RepeatRules.WORKDAYS
            else if (m.raw == "每周末") repeatWeekdays = "6,7"
            else {
                val days = Regex("[一二三四五六日天1-7]").findAll(m.raw).map {
                    when (it.value) {
                        "一", "1" -> 1; "二", "2" -> 2; "三", "3" -> 3; "四", "4" -> 4
                        "五", "5" -> 5; "六", "6" -> 6; else -> 7
                    }
                }.distinct().sorted().joinToString(",")
                if (days.isNotEmpty()) repeatWeekdays = days
            }
        }
        val important = accepted.any { it.type == "IMPORTANT" }
        return SmartParseDto(
            title = cleaned.toString().replace(Regex("\\s{2,}"), " ").trim(),
            dueDate = accepted.firstOrNull { it.type == "DATE" }?.value as? String,
            dueTime = accepted.firstOrNull { it.type == "TIME" }?.value as? String,
            important = important,
            priority = if (important) "HIGH" else "NONE",
            repeatType = repeatType,
            repeatWeekdays = repeatWeekdays,
            listName = accepted.firstOrNull { it.type == "LIST" }?.value as? String,
            tagNames = accepted.filter { it.type == "TAG" }.map { it.value as String }.distinct(),
            myDay = accepted.any { it.type == "MY_DAY" },
            tokens = accepted.sortedBy { it.start }.map { m ->
                SmartTokenDto(type = m.type, raw = m.raw, start = m.start, end = m.end, value = JsonPrimitive(m.value.toString()), label = m.label)
            },
        )
    }

    private fun dateValue(raw: String): String {
        val today = DateUtils.today()
        return when (raw) {
            "今天" -> today
            "明天" -> DateUtils.plusDays(today, 1)
            "后天" -> DateUtils.plusDays(today, 2)
            "大后天" -> DateUtils.plusDays(today, 3)
            else -> {
                val day = when (raw.last()) {
                    '一' -> 1; '二' -> 2; '三' -> 3; '四' -> 4; '五' -> 5; '六' -> 6; else -> 7
                }
                val now = LocalDate.parse(today)
                var diff = (day - now.dayOfWeek.value + 7) % 7
                if (diff == 0) diff = 7
                DateUtils.plusDays(today, diff)
            }
        }
    }

    private fun timeValue(raw: String): String {
        val m = Regex("(上午|早上|中午|下午|晚上|傍晚)?\\s*(\\d{1,2})\\s*[点:：]\\s*(半|\\d{1,2})?").find(raw)!!
        val meridian = m.groupValues[1]
        var hour = m.groupValues[2].toInt().coerceIn(0, 23)
        val minute = if (m.groupValues[3] == "半") 30 else (m.groupValues[3].toIntOrNull() ?: 0).coerceIn(0, 59)
        when (meridian) {
            "下午", "晚上", "傍晚" -> if (hour < 12) hour += 12
            "上午", "早上" -> if (hour == 12) hour = 0
            else -> if (hour in 1..6) hour += 12
        }
        return String.format("%02d:%02d", hour, minute)
    }
}
