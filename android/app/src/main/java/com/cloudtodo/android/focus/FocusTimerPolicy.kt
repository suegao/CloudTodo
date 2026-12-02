package com.cloudtodo.android.focus

/** 专注计时纯函数，便于固定时钟测试。 */
object FocusTimerPolicy {

    fun remainingSeconds(endAtMillis: Long, nowMillis: Long): Int =
        ((endAtMillis - nowMillis) / 1000L).toInt().coerceAtLeast(0)

    fun actualSeconds(totalSeconds: Int, remainingSeconds: Int): Int =
        (totalSeconds - remainingSeconds).coerceIn(0, totalSeconds)

    fun isComplete(remainingSeconds: Int): Boolean = remainingSeconds <= 0
}
