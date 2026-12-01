package com.cloudtodo.android

import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.data.remote.dto.SmartParseDto
import com.cloudtodo.android.data.remote.dto.SmartTokenDto
import com.cloudtodo.android.data.remote.dto.TaskDto
import com.cloudtodo.android.data.repository.toDto
import com.cloudtodo.android.data.repository.toEntity
import com.cloudtodo.android.domain.model.ParsedRepeatResolver
import com.cloudtodo.android.domain.model.RepeatRules
import com.cloudtodo.android.util.SmartParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RepeatRulesTest {

    @Test
    fun legacyWeekdays_mapsToDailyWithMondayToFriday() {
        val rule = RepeatRules.validate("WEEKDAYS", 1, null, null, null, null, null)
        assertEquals("DAILY", rule.type)
        assertEquals("1,2,3,4,5", rule.weekdays)

        val entity = TaskDto(id = "legacy", title = "工作日", repeatType = "WEEKDAYS").toEntity()
        assertEquals("DAILY", entity.repeatType)
        assertEquals("1,2,3,4,5", entity.repeatWeekdays)
        assertEquals("DAILY", entity.toDto().repeatType)
        assertEquals("1,2,3,4,5", entity.toDto().repeatWeekdays)
    }

    @Test
    fun smartParser_workdayUsesSupportedDailyRule() {
        val parsed = SmartParser.parse("工作日 写周报")
        assertEquals("DAILY", parsed.repeatType)
        assertEquals("1,2,3,4,5", parsed.repeatWeekdays)
        assertEquals("写周报", parsed.title)
    }

    @Test
    fun invalidRepeatValues_areRejected() {
        assertThrows(IllegalArgumentException::class.java) { RepeatRules.validate("DAILY", 0, null, null, null, null, null) }
        assertThrows(IllegalArgumentException::class.java) { RepeatRules.validate("MONTHLY", 1, null, 0, null, null, null) }
        assertThrows(IllegalArgumentException::class.java) { RepeatRules.validate("MONTHLY", 1, null, 32, null, null, null) }
        assertThrows(IllegalArgumentException::class.java) { RepeatRules.validate("DAILY", 1, null, null, null, 0, null) }
        assertThrows(IllegalArgumentException::class.java) { RepeatRules.validate("DAILY", 1, null, null, null, null, 0) }
        assertThrows(IllegalArgumentException::class.java) { RepeatRules.validate("DAILY", 1, null, null, "not-a-date", null, null) }
        assertThrows(IllegalArgumentException::class.java) { RepeatRules.validate("WEEKLY", 1, "1,8", null, null, null, null) }
    }

    @Test
    fun validRepeatBoundaries_areAccepted() {
        val rule = RepeatRules.validate("MONTHLY", 1, null, 31, "2027-01-01", 1, 1)
        assertEquals(31, rule.dayOfMonth)
        assertEquals(1, rule.count)
        assertEquals(1, rule.occurrence)
    }

    @Test
    fun manualRepeat_isNotOverwrittenByParsedNoneOrDefaultInterval() {
        val manual = RepeatRules.validate("MONTHLY", 3, null, 15, null, 12, null)
        val parsed = SmartParseDto(title = "任务", repeatType = "NONE", repeatInterval = 1)
        assertEquals(manual, ParsedRepeatResolver.resolve(parsed, manual, manualSelected = true))
    }

    @Test
    fun validRepeatToken_overridesManualSelection() {
        val manual = RepeatRules.validate("MONTHLY", 3, null, 15, null, 12, null)
        val parsed = SmartParseDto(
            title = "任务",
            repeatType = "WEEKLY",
            repeatInterval = 1,
            repeatWeekdays = "1,3",
            tokens = listOf(SmartTokenDto(type = "REPEAT", raw = "每周一三", start = 0, end = 4)),
        )
        val resolved = ParsedRepeatResolver.resolve(parsed, manual, manualSelected = true)
        assertEquals("WEEKLY", resolved.type)
        assertEquals("1,3", resolved.weekdays)
    }

    @Test
    fun parsedRepeat_withoutManualSelection_canApply() {
        val manual = RepeatRules.validate("NONE", 1, null, null, null, null, null)
        val parsed = SmartParseDto(title = "任务", repeatType = "DAILY", repeatInterval = 2)
        val resolved = ParsedRepeatResolver.resolve(parsed, manual, manualSelected = false)
        assertEquals("DAILY", resolved.type)
        assertEquals(2, resolved.interval)
    }

    @Test
    fun entityLegacyWeekdays_neverSerializedUnsupportedEnum() {
        val dto = TaskEntity(id = "t", title = "旧数据", repeatType = "WEEKDAYS").toDto()
        assertEquals("DAILY", dto.repeatType)
        assertEquals("1,2,3,4,5", dto.repeatWeekdays)
        assertNull(dto.repeatDayOfMonth)
    }
}
