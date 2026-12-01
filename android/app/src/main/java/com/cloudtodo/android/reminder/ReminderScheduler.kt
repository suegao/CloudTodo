package com.cloudtodo.android.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.cloudtodo.android.MainActivity
import com.cloudtodo.android.R
import com.cloudtodo.android.ServiceLocator
import com.cloudtodo.android.util.DateUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 任务提醒：非精确闹钟 + 到达时重新读取 Room 校验任务状态。 */
object ReminderScheduler {

    @Volatile
    var notificationsEnabled: Boolean = true
        internal set

    fun scheduleOrCancel(context: Context, taskId: String, title: String, reminderAt: String?) {
        if (!notificationsEnabled) {
            cancel(context, taskId)
            return
        }
        val millis = DateUtils.parseReminderMillis(reminderAt)
        if (millis == null || millis <= System.currentTimeMillis()) {
            cancel(context, taskId)
        } else {
            schedule(context, taskId, title, millis)
        }
    }

    fun schedule(context: Context, taskId: String, title: String, triggerAtMillis: Long) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            putExtra(ReminderReceiver.EXTRA_TASK_TITLE, title)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            taskId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val alarm = context.getSystemService(AlarmManager::class.java)
        alarm.setWindow(AlarmManager.RTC_WAKEUP, triggerAtMillis, 10 * 60 * 1000L, pending)
    }

    fun cancel(context: Context, taskId: String) {
        val intent = Intent(context, ReminderReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            taskId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java).cancel(pending)
        NotificationManagerCompat.from(context).cancel(taskId.hashCode())
    }

    /** 先取消所有已知任务旧闹钟，再仅重排有效未来提醒，覆盖远程清空 reminderAt。 */
    suspend fun rescheduleAll(context: Context) {
        notificationsEnabled = ServiceLocator.settings.notificationsEnabled.first()
        val plan = ReminderPolicy.plan(ServiceLocator.database.taskDao().reminderTasks(), notificationsEnabled)
        plan.cancelTaskIds.forEach { cancel(context, it) }
        plan.scheduleTasks.forEach { task ->
            scheduleOrCancel(context, task.id, task.title, task.reminderAt)
        }
    }

    /** 登出/切换服务器前清理全部旧闹钟。 */
    suspend fun cancelAllKnown(context: Context) {
        ServiceLocator.database.taskDao().reminderTasks().forEach { cancel(context, it.id) }
    }

    suspend fun setNotificationsEnabled(context: Context, enabled: Boolean) {
        ServiceLocator.settings.setNotificationsEnabled(enabled)
        notificationsEnabled = enabled
        rescheduleAll(context)
    }
}

/** 提醒到达：重新读取 Room，已删除/彻底清除/已完成/取消提醒的任务不再通知。 */
class ReminderReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_TASK_TITLE = "task_title"
        const val CHANNEL_ID = "task_reminders"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val fallbackTitle = intent.getStringExtra(EXTRA_TASK_TITLE) ?: "任务提醒"
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!ReminderScheduler.notificationsEnabled) return@launch
                val task = ServiceLocator.database.taskDao().getById(taskId)
                val trigger = DateUtils.parseReminderMillis(task?.reminderAt)
                val now = System.currentTimeMillis()
                if (task == null || task.deleted || task.purged || task.completed ||
                    trigger == null || trigger > now + 60_000L
                ) return@launch
                ensureChannel(context)
                val contentIntent = Intent(context, MainActivity::class.java).apply {
                    putExtra(EXTRA_TASK_ID, taskId)
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                val contentPending = PendingIntent.getActivity(
                    context,
                    taskId.hashCode(),
                    contentIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle("任务提醒")
                    .setContentText(task.title.ifBlank { fallbackTitle })
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(contentPending)
                    .build()
                if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                    runCatching { NotificationManagerCompat.from(context).notify(taskId.hashCode(), notification) }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.reminder_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }
}

/** 开机后重排提醒 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { ReminderScheduler.rescheduleAll(context) }
        }
    }
}
