package com.cloudtodo.android

import android.app.Application
import com.cloudtodo.android.reminder.ReminderScheduler
import com.cloudtodo.android.sync.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CloudTodoApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
        SyncScheduler.schedulePeriodic(this)
        // 启动时重排任务提醒
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { ReminderScheduler.rescheduleAll(this@CloudTodoApplication) }
        }
    }
}
