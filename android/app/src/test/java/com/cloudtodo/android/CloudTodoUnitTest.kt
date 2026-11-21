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
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.data.remote.dto.TaskDto
import com.cloudtodo.android.data.repository.toDto
import com.cloudtodo.android.data.repository.toEntity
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
        assertTrue(!entity.dirty) // 拉取落库视为已同步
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
