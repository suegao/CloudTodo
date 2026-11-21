package com.cloudtodo.android.sync

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * 同步调度：本地修改后立即同步 + 每 15 分钟周期同步。
 *
 * 注意：不用 NetworkType.CONNECTED 约束——系统网络验证（captive portal 探测）失败时
 * （如模拟器探测 google 失败、部分国内网络），CONNECTED 约束可能永不满足导致同步卡死；
 * 连接失败由 SyncWorker 捕获并返回 Result.retry 兜底。
 */
object SyncScheduler {

    private const val NOW_WORK = "cloudtodo-sync-now"
    private const val PERIODIC_WORK = "cloudtodo-sync-periodic"

    fun requestNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(NOW_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
