package com.cloudtodo.android.domain.model

import java.time.LocalDate
import java.util.UUID

/** 与 Web/服务端一致的打卡确定性 UUID，避免同一天双端生成不同记录。 */
object HabitCheckinId {
    fun of(habitId: String, date: LocalDate): String =
        UUID.nameUUIDFromBytes("habit:$habitId:$date".toByteArray(Charsets.UTF_8)).toString()
}
