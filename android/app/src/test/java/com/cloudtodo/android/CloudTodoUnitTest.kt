package com.cloudtodo.android

import android.content.Context
import androidx.room.Room
import com.cloudtodo.android.data.local.db.dao.AttachmentDao
import com.cloudtodo.android.data.local.db.dao.ListDao
import com.cloudtodo.android.data.local.db.dao.StepDao
import com.cloudtodo.android.data.local.db.dao.TaskDao
import com.cloudtodo.android.data.local.db.entity.AttachmentEntity
import com.cloudtodo.android.data.local.db.entity.ListEntity
import com.cloudtodo.android.data.local.db.entity.StepEntity
import com.cloudtodo.android.data.local.db.entity.TagEntity
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.data.remote.dto.TagDto
import com.cloudtodo.android.domain.model.FilterSpec
import com.cloudtodo.android.domain.model.TaskFilter
import com.cloudtodo.android.domain.model.TaskGrouper
import com.cloudtodo.android.domain.model.TaskPriority
import com.cloudtodo.android.domain.model.effectivePriority
import com.cloudtodo.android.data.remote.dto.TaskDto
import com.cloudtodo.android.data.repository.toDto
import com.cloudtodo.android.data.repository.toEntity
import com.cloudtodo.android.util.SmartParser
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Android 端纯逻辑单元测试（JVM，无需设备）。
 */
class CloudTodoUnitTest {

    @Test
    fun nextOccurrence_daily() {
        val base = LocalDate.of(2026, 11, 19)
        assertEquals(LocalDate.of(2026, 11, 20), com.cloudtodo.android.util.DateUtils.nextOccurrence(base, "DAILY", 1))
        assertEquals(LocalDate.of(2026, 11, 22), com.cloudtodo.android.util.DateUtils.nextOccurrence(base, "DAILY", 3))
    }

    @Test
    fun nextOccurrence_weekly_monthly_yearly() {
        val base = LocalDate.of(2026, 11, 19)
        assertEquals(LocalDate.of(2026, 11, 26), com.cloudtodo.android.util.DateUtils.nextOccurrence(base, "WEEKLY", 1))
        assertEquals(LocalDate.of(2026, 12, 19), com.cloudtodo.android.util.DateUtils.nextOccurrence(base, "MONTHLY", 1))
        assertEquals(LocalDate.of(2027, 11, 19), com.cloudtodo.android.util.DateUtils.nextOccurrence(base, "YEARLY", 1))
        assertNull(com.cloudtodo.android.util.DateUtils.nextOccurrence(base, "NONE", 1))
    }

    @Test
    fun formatDue() {
        val today = com.cloudtodo.android.util.DateUtils.today()
        assertEquals("今天", com.cloudtodo.android.util.DateUtils.formatDue(today))
        assertEquals("明天", com.cloudtodo.android.util.DateUtils.formatDue(com.cloudtodo.android.util.DateUtils.plusDays(today, 1)))
        assertEquals("已逾期", com.cloudtodo.android.util.DateUtils.formatDue(com.cloudtodo.android.util.DateUtils.plusDays(today, -1)))
    }

    @Test
    fun reminderMillis_parsing() {
        val millis = com.cloudtodo.android.util.DateUtils.parseReminderMillis("2099-01-15T09:30")
        assertTrue(millis != null && millis > System.currentTimeMillis())
        assertNull(com.cloudtodo.android.util.DateUtils.parseReminderMillis(null))
        assertNull(com.cloudtodo.android.util.DateUtils.parseReminderMillis(""))
    }

    @Test
    fun fileSizeFormat() {
        assertEquals("512 B", com.cloudtodo.android.util.DateUtils.formatFileSize(512))
        assertEquals("1.0 KB", com.cloudtodo.android.util.DateUtils.formatFileSize(1024))
        assertEquals("1.0 MB", com.cloudtodo.android.util.DateUtils.formatFileSize(1024L * 1024L))
    }

    @Test
    fun isoNowIsLexicographicallyComparable() {
        val t1 = com.cloudtodo.android.util.DateUtils.nowIso()
        Thread.sleep(1100)
        val t2 = com.cloudtodo.android.util.DateUtils.nowIso()
        assertTrue(t2 > t1)
        assertTrue(t1.endsWith("Z"))
        assertEquals(20, t1.length) // yyyy-MM-ddTHH:mm:ssZ
    }

    @Test
    fun taskEntityDefaults() {
        val task = TaskEntity(id = "t1", title = "测试")
        assertTrue(!task.completed)
        assertTrue(!task.dirty) // 默认无未推送修改（拉取落库时显式传 dirty=false）
        assertEquals("NONE", task.repeatType)
        assertNull(task.dueDate)
        assertNull(task.dueTime)
        assertNull(task.dueEndTime)
        assertTrue(!task.deleted)
        assertTrue(!task.purged)
        assertEquals("NONE", task.priority)
        assertNull(task.repeatWeekdays)
        assertNull(task.repeatDayOfMonth)
        assertNull(task.repeatUntil)
        assertNull(task.repeatCount)
        assertNull(task.repeatOccurrence)
    }

    @Test
    fun dtoToEntityMapping() {
        val dto = TaskDto(
            id = "t2", listId = "l1", title = "标题", notes = "备注",
            dueDate = "2026-11-20", dueTime = "15:00", dueEndTime = "17:00",
            reminderAt = "2026-11-20T09:00",
            important = true, myDayDate = "2026-11-19", completed = true,
            repeatType = "DAILY",
            repeatInterval = 2, sortOrder = 10.0, steps = emptyList(),
            repeatWeekdays = "1,3,5", repeatDayOfMonth = 12, repeatUntil = "2027-01-01",
            repeatCount = 20, repeatOccurrence = 4, priority = "HIGH", purged = true,
            attachmentCount = 0, createdAt = "2026-11-19T08:00:00", updatedAt = "2026-11-19T10:00:00",
        )
        val entity = dto.toEntity()
        assertEquals("t2", entity.id)
        assertEquals("l1", entity.listId)
        assertTrue(entity.important)
        assertTrue(entity.completed)
        assertEquals("2026-11-20", entity.dueDate)
        assertEquals("15:00", entity.dueTime)
        assertEquals("17:00", entity.dueEndTime)
        assertEquals("DAILY", entity.repeatType)
        assertEquals(2, entity.repeatInterval)
        assertEquals(10.0, entity.sortOrder!!, 0.001)
        assertEquals("1,3,5", entity.repeatWeekdays)
        assertEquals(12, entity.repeatDayOfMonth)
        assertEquals("2027-01-01", entity.repeatUntil)
        assertEquals(20, entity.repeatCount)
        assertEquals(4, entity.repeatOccurrence)
        assertTrue(entity.purged)
        assertEquals("HIGH", entity.toDto().priority)
        assertTrue(!entity.dirty) // 拉取落库视为已同步
    }

    @Test
    fun taskEntityDefaults_haveNoTags() {
        val task = TaskEntity(id = "t4", title = "无标签")
        assertTrue(task.tagIds.isEmpty())
    }

    @Test
    fun dtoToEntityMapping_carriesTagIds() {
        val dto = TaskDto(
            id = "t5", title = "带标签", tagIds = listOf("g1", "g3"),
        )
        val entity = dto.toEntity()
        assertEquals(listOf("g1", "g3"), entity.tagIds)
        // 回传 DTO 时标签原样保留（同步协议靠它传递任务↔标签引用）
        assertEquals(listOf("g1", "g3"), entity.toDto().tagIds)
    }

    @Test
    fun tagDtoEntityMapping() {
        val dto = TagDto(id = "g1", name = "工作", updatedAt = "2026-11-19T10:00:00")
        val entity = dto.toEntity()
        assertEquals("g1", entity.id)
        assertEquals("工作", entity.name)
        assertTrue(!entity.deleted)
        assertTrue(!entity.dirty) // 拉取落库视为已同步
        // 回传时保留名称与删除标记
        val back = entity.toDto()
        assertEquals("工作", back.name)
        assertTrue(!back.deleted)
    }

    @Test
    fun filterSpec_key_forTag() {
        val spec = FilterSpec(TaskFilter.TAG, tagId = "g1")
        assertEquals("tag:g1", spec.key)
        assertEquals("list:l1", FilterSpec(TaskFilter.LIST, listId = "l1").key)
    }

    @Test
    fun important_isCompatibleWithHighPriority() {
        val legacy = TaskEntity(id = "legacy", title = "旧数据", important = true)
        assertEquals(TaskPriority.HIGH, legacy.effectivePriority)
        assertEquals("HIGH", legacy.toDto().priority)
        assertTrue(legacy.toDto().important)

        val low = legacy.copy(priority = TaskPriority.LOW.name)
        assertEquals(TaskPriority.LOW, low.effectivePriority)
        assertTrue(!low.toDto().important)
    }

    @Test
    fun smartParser_bareAndChineseTimes() {
        assertEquals("15:00", SmartParser.parse("3点 开会").dueTime)
        assertEquals("15:00", SmartParser.parse("下午3点 开会").dueTime)
        assertEquals("03:00", SmartParser.parse("早上3点 开会").dueTime)
        assertEquals("03:00", SmartParser.parse("上午3点 开会").dueTime)
        assertEquals("12:00", SmartParser.parse("中午12点 开会").dueTime)
        assertEquals("开会", SmartParser.parse("明天下午3点 开会").title)
    }

    @Test
    fun smartParser_tokensCoverRawRangesAndRepeatWeekdays() {
        val parsed = SmartParser.parse("每周一三 15点 写周报 #工作")
        assertEquals("WEEKLY", parsed.repeatType)
        assertEquals("1,3", parsed.repeatWeekdays)
        assertEquals("15:00", parsed.dueTime)
        assertEquals(listOf("工作"), parsed.tagNames)
        val repeat = parsed.tokens.first { it.type == "REPEAT" }
        assertEquals("每周一三", "每周一三 15点 写周报 #工作".substring(repeat.start, repeat.end))
        assertTrue(parsed.tokens.all { it.raw.isNotEmpty() && it.end > it.start })
    }

    @Test
    fun taskGrouper_plannedUsesFiveOrderedBuckets() {
        val tasks = listOf("2026-11-30", "2026-12-01", "2026-12-02", "2026-12-04", "2026-12-10")
            .mapIndexed { index, date -> TaskEntity(id = "t$index", title = "任务", dueDate = date) }
        val groups = TaskGrouper.group(tasks, TaskFilter.PLANNED, "2026-12-01")
        assertEquals(listOf("已逾期", "今天", "明天", "本周", "以后"), groups.map { it.label })
        assertEquals(listOf(1, 1, 1, 1, 1), groups.map { it.tasks.size })
    }

    @Test
    fun taskGrouper_completedGroupsByDateDescending() {
        val tasks = listOf(
            TaskEntity(id = "a", title = "A", completed = true, updatedAt = "2026-11-30T10:00:00Z"),
            TaskEntity(id = "b", title = "B", completed = true, updatedAt = "2026-12-01T10:00:00Z"),
        )
        val groups = TaskGrouper.group(tasks, TaskFilter.COMPLETED, "2026-12-01")
        assertEquals(listOf("今天完成", "11月30日完成"), groups.map { it.label })
    }

    @Test
    fun reminderMillis_utcUsesInstantNotLocalWallClock() {
        val expected = java.time.Instant.parse("2099-01-15T09:30:00Z").toEpochMilli()
        assertEquals(expected, com.cloudtodo.android.util.DateUtils.parseReminderMillis("2099-01-15T09:30:00Z"))
    }

    @Test
    fun entityToDtoMapping_keepsTimeFields() {
        val entity = TaskEntity(
            id = "t3", title = "带起止时间的任务",
            dueDate = "2026-11-21", dueTime = "09:30", dueEndTime = "11:00",
            important = true, dirty = true,
        )
        val dto = entity.toDto() // push 协议不含 dirty（本地概念），需保留起止时间
        assertEquals("09:30", dto.dueTime)
        assertEquals("11:00", dto.dueEndTime)
        assertTrue(!dto.deleted)
    }
}
