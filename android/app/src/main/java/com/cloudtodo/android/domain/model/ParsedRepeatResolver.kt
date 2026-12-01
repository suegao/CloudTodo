package com.cloudtodo.android.domain.model

import com.cloudtodo.android.data.remote.dto.SmartParseDto

/** 解析出的 NONE/1 不得覆盖用户手动选择的重复规则；只有有效 REPEAT token 才可覆盖。 */
object ParsedRepeatResolver {
    fun resolve(
        parsed: SmartParseDto,
        manual: RepeatRules.Rule,
        manualSelected: Boolean,
    ): RepeatRules.Rule {
        val hasRepeatToken = parsed.tokens.any { it.type.startsWith("REPEAT", ignoreCase = true) && it.raw.isNotBlank() }
        val parsedRule = runCatching {
            RepeatRules.validate(
                parsed.repeatType,
                parsed.repeatInterval,
                parsed.repeatWeekdays,
                parsed.repeatDayOfMonth,
                parsed.repeatUntil,
                parsed.repeatCount,
                parsed.repeatOccurrence,
            )
        }.getOrNull()
        return when {
            hasRepeatToken && parsedRule != null && parsedRule.type != "NONE" -> parsedRule
            !manualSelected && parsedRule != null -> parsedRule
            else -> manual
        }
    }
}
