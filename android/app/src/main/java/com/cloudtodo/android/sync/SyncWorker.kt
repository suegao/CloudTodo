package com.cloudtodo.android.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cloudtodo.android.ServiceLocator

/** 后台同步 Worker：push 本地修改 + pull 服务端变更 */
class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // 未登录则跳过
        if (ServiceLocator.tokenState.value.isNullOrBlank()) return Result.success()
        val result = ServiceLocator.repository.sync()
        return if (result.ok) Result.success() else Result.retry()
    }
}
