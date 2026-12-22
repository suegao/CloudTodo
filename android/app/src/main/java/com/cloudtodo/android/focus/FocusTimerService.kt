package com.cloudtodo.android.focus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.cloudtodo.android.MainActivity
import com.cloudtodo.android.R
import com.cloudtodo.android.ServiceLocator
import com.cloudtodo.android.data.prefs.ActiveFocusTimer
import com.cloudtodo.android.util.DateUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.Locale
import kotlin.random.Random

/** 前台专注计时服务：计时、通知与本地白噪音；记录保存后参与现有云同步。 */
class FocusTimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var store: com.cloudtodo.android.data.prefs.FocusTimerStore
    private lateinit var audioManager: AudioManager
    private var timer: ActiveFocusTimer? = null
    private var tickerJob: Job? = null
    private var noisePlayer: WhiteNoisePlayer? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    /**
     * 计时器落盘与清空必须互斥：ticker 每秒 saveActive，停止时 clearActive 走 appScope，
     * 两个协程若并发写 DataStore 可能把已结束的计时器写回去（下次冷启动出现幽灵计时器）。
     */
    private val storeMutex = Mutex()

    /** 一旦进入停止/结束流程，后续 persistCurrent 一律作废。 */
    @Volatile
    private var stopping = false

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change < 0) {
            noisePlayer?.stop()
            noisePlayer = null
            timer = timer?.copy(noiseEnabled = false)
            persistCurrent()
            publishCurrent()
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = ServiceLocator.focusTimerStore
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        ensureChannel()
        startForeground(NOTIFICATION_ID, buildNotification("准备开始"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startFromIntent(intent)
            ACTION_RESTORE -> restore()
            ACTION_PAUSE -> pause()
            ACTION_RESUME -> resume()
            ACTION_STOP_SAVE -> stop(save = true)
            ACTION_DISCARD -> stop(save = false)
            ACTION_NOISE -> setNoise(intent.getBooleanExtra(EXTRA_NOISE, false))
        }
        return START_NOT_STICKY
    }

    private fun startFromIntent(intent: Intent) {
        if (timer?.running == true) return
        stopping = false
        val mode = intent.getStringExtra(EXTRA_MODE) ?: "focus"
        val duration = intent.getIntExtra(EXTRA_DURATION, 25 * 60).coerceIn(60, 7200)
        val now = System.currentTimeMillis()
        val current = ActiveFocusTimer(
            mode = mode,
            totalSeconds = duration,
            remainingSeconds = duration,
            running = true,
            endAtMillis = now + duration * 1000L,
            startedAt = DateUtils.nowIso(),
            focusDate = LocalDate.now().toString(),
            taskId = intent.getStringExtra(EXTRA_TASK_ID),
            noiseEnabled = intent.getBooleanExtra(EXTRA_NOISE, false),
        )
        timer = current
        publishCurrent()
        persistCurrent()
        startTicker()
        syncNoise()
        updateNotification()
    }

    private fun restore() {
        scope.launch {
            stopping = false
            val saved = store.activeTimer.first() ?: return@launch
            timer = saved
            publishCurrent()
            updateNotification()
            if (saved.running) {
                val endAt = saved.endAtMillis ?: System.currentTimeMillis()
                val remaining = FocusTimerPolicy.remainingSeconds(endAt, System.currentTimeMillis())
                if (FocusTimerPolicy.isComplete(remaining)) complete() else {
                    timer = saved.copy(remainingSeconds = remaining)
                    publishCurrent()
                    persistCurrent()
                    startTicker()
                    syncNoise()
                    updateNotification()
                }
            }
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (true) {
                delay(1000)
                val current = timer ?: break
                if (!current.running) break
                val endAt = current.endAtMillis ?: break
                val remaining = FocusTimerPolicy.remainingSeconds(endAt, System.currentTimeMillis())
                timer = current.copy(remainingSeconds = remaining)
                if (FocusTimerPolicy.isComplete(remaining)) {
                    complete()
                    break
                }
                publishCurrent()
                persistCurrent()
                updateNotification()
            }
        }
    }

    private fun pause() {
        val current = timer ?: return
        if (!current.running) return
        val remaining = FocusTimerPolicy.remainingSeconds(
            current.endAtMillis ?: System.currentTimeMillis(),
            System.currentTimeMillis(),
        )
        timer = current.copy(running = false, remainingSeconds = remaining, endAtMillis = null)
        tickerJob?.cancel()
        stopNoise()
        publishCurrent()
        persistCurrent()
        updateNotification()
    }

    private fun resume() {
        val current = timer ?: return
        if (current.running) return
        timer = current.copy(running = true, endAtMillis = System.currentTimeMillis() + current.remainingSeconds * 1000L)
        publishCurrent()
        persistCurrent()
        startTicker()
        syncNoise()
        updateNotification()
    }

    private fun setNoise(enabled: Boolean) {
        val current = timer ?: return
        timer = current.copy(noiseEnabled = enabled)
        publishCurrent()
        persistCurrent()
        syncNoise()
    }

    private fun stop(save: Boolean) {
        val current = timer
        tickerJob?.cancel()
        stopNoise()
        if (save && current != null && current.mode == "focus") {
            saveSession(current, if (FocusTimerPolicy.isComplete(current.remainingSeconds)) "COMPLETED" else "STOPPED")
        }
        timer = null
        _state.value = null
        clearActiveTimer()
        stopSelf()
    }

    private fun complete() {
        val current = timer ?: return
        tickerJob?.cancel()
        stopNoise()
        val completed = current.copy(running = false, remainingSeconds = 0, endAtMillis = null)
        timer = completed
        if (completed.mode == "focus") saveSession(completed, "COMPLETED")
        _state.value = null
        clearActiveTimer()
        showCompletionNotification(if (completed.mode == "focus") "专注完成，已保存记录" else "休息结束")
        stopSelf()
    }

    private fun saveSession(current: ActiveFocusTimer, status: String) {
        if (current.mode != "focus") return
        val actual = if (status == "COMPLETED") {
            current.totalSeconds
        } else {
            FocusTimerPolicy.actualSeconds(current.totalSeconds, current.remainingSeconds)
        }
        if (actual < 1) return
        val startedAt = current.startedAt ?: DateUtils.nowIso()
        ServiceLocator.appScope.launch {
            ServiceLocator.repository.saveFocusSession(
                taskId = current.taskId,
                focusDate = current.focusDate,
                startedAt = startedAt,
                endedAt = DateUtils.nowIso(),
                plannedDurationSeconds = current.totalSeconds,
                actualDurationSeconds = actual,
                status = status,
            )
        }
    }

    private fun persistCurrent() {
        if (stopping) return
        val current = timer ?: return
        scope.launch {
            storeMutex.withLock {
                // 拿到锁后再判一次：停止流程可能已经在排队等锁
                if (!stopping) store.saveActive(current)
            }
        }
    }

    /** 停止/结束时清空本地活动计时器；与 persistCurrent 共用锁，保证最终落盘状态一定是「已清空」。 */
    private fun clearActiveTimer() {
        stopping = true
        ServiceLocator.appScope.launch {
            storeMutex.withLock { store.clearActive() }
        }
    }

    private fun publishCurrent() {
        _state.value = timer
    }

    private fun syncNoise() {
        val current = timer
        val shouldPlay = current != null && current.running && current.mode == "focus" && current.noiseEnabled
        if (!shouldPlay) {
            stopNoise()
            return
        }
        if (!requestAudioFocus()) {
            timer = current.copy(noiseEnabled = false)
            publishCurrent()
            persistCurrent()
            return
        }
        if (noisePlayer == null) noisePlayer = WhiteNoisePlayer().also { it.start() }
    }

    private fun requestAudioFocus(): Boolean {
        val request = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build().also { audioFocusRequest = it }
        return audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun releaseAudioFocus() {
        audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        audioFocusRequest = null
    }

    private fun stopNoise() {
        noisePlayer?.stop()
        noisePlayer = null
        releaseAudioFocus()
    }

    private fun ensureChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.focus_timer_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.focus_timer_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val open = Intent(this, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_FOCUS, true)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val content = PendingIntent.getActivity(
            this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.focus_timer_title))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(content)
            .build()
    }

    private fun showCompletionNotification(text: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.focus_timer_title))
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(COMPLETION_NOTIFICATION_ID, notification)
    }

    private fun updateNotification(text: String? = null) {
        val current = timer
        val label = text ?: current?.let {
            val mode = when (it.mode) {
                "short" -> "短休息"
                "long" -> "长休息"
                else -> "专注"
            }
            "$mode ${formatClock(it.remainingSeconds)}"
        } ?: "准备开始"
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(label))
    }

    private fun formatClock(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        return String.format(Locale.getDefault(), "%02d:%02d", safe / 60, safe % 60)
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        stopNoise()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private class WhiteNoisePlayer {
        @Volatile private var running = false
        private var track: AudioTrack? = null
        private var thread: Thread? = null

        fun start() {
            if (running) return
            val sampleRate = 44100
            val minBuffer = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val bufferSize = maxOf(minBuffer, 4096)
            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track = audioTrack
            audioTrack.play()
            running = true
            thread = Thread {
                val buffer = ShortArray(1024)
                try {
                    while (running) {
                        for (i in buffer.indices) buffer[i] = (Random.nextDouble() * 2 - 1).toInt().toShort()
                        audioTrack.write(buffer, 0, buffer.size)
                    }
                } catch (_: Exception) {
                    // 停止或音频设备变化时直接退出写入线程。
                }
            }.also { it.start() }
        }

        fun stop() {
            running = false
            thread?.interrupt()
            thread = null
            track?.run {
                runCatching { stop() }
                release()
            }
            track = null
        }
    }

    companion object {
        const val ACTION_START = "com.cloudtodo.android.action.FOCUS_START"
        const val ACTION_RESTORE = "com.cloudtodo.android.action.FOCUS_RESTORE"
        const val ACTION_PAUSE = "com.cloudtodo.android.action.FOCUS_PAUSE"
        const val ACTION_RESUME = "com.cloudtodo.android.action.FOCUS_RESUME"
        const val ACTION_STOP_SAVE = "com.cloudtodo.android.action.FOCUS_STOP_SAVE"
        const val ACTION_DISCARD = "com.cloudtodo.android.action.FOCUS_DISCARD"
        const val ACTION_NOISE = "com.cloudtodo.android.action.FOCUS_NOISE"
        const val EXTRA_MODE = "mode"
        const val EXTRA_DURATION = "duration"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_NOISE = "noise"
        const val EXTRA_OPEN_FOCUS = "open_focus"
        const val CHANNEL_ID = "focus_timer"
        private const val NOTIFICATION_ID = 4201
        private const val COMPLETION_NOTIFICATION_ID = 4202

        private val _state = MutableStateFlow<ActiveFocusTimer?>(null)
        val state: StateFlow<ActiveFocusTimer?> = _state.asStateFlow()

        fun start(context: Context, mode: String, durationSeconds: Int, taskId: String?, noiseEnabled: Boolean) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, mode)
                putExtra(EXTRA_DURATION, durationSeconds)
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_NOISE, noiseEnabled)
            }
            context.startForegroundService(intent)
        }

        fun pause(context: Context) = context.startService(Intent(context, FocusTimerService::class.java).setAction(ACTION_PAUSE))
        fun resume(context: Context) = context.startService(Intent(context, FocusTimerService::class.java).setAction(ACTION_RESUME))
        fun stop(context: Context) = context.startService(Intent(context, FocusTimerService::class.java).setAction(ACTION_STOP_SAVE))
        fun discard(context: Context) = context.startService(Intent(context, FocusTimerService::class.java).setAction(ACTION_DISCARD))
        fun setNoise(context: Context, enabled: Boolean) = context.startService(
            Intent(context, FocusTimerService::class.java).setAction(ACTION_NOISE).putExtra(EXTRA_NOISE, enabled),
        )

        /** 登出或切换服务器时清理当前设备的活动计时器。 */
        fun resetLocal(context: Context) {
            if (_state.value != null) {
                context.startService(Intent(context, FocusTimerService::class.java).setAction(ACTION_DISCARD))
            }
            _state.value = null
            ServiceLocator.appScope.launch { ServiceLocator.focusTimerStore.clearActive() }
        }

        /** 进程重启后按结束时间补结算，并恢复仍有效的计时器。 */
        suspend fun settleIfNeeded(context: Context) {
            val saved = ServiceLocator.focusTimerStore.activeTimer.first() ?: return
            if (saved.running && saved.endAtMillis != null && saved.endAtMillis <= System.currentTimeMillis()) {
                if (saved.mode == "focus") {
                    ServiceLocator.repository.saveFocusSession(
                        taskId = saved.taskId,
                        focusDate = saved.focusDate,
                        startedAt = saved.startedAt ?: DateUtils.nowIso(),
                        endedAt = DateUtils.nowIso(),
                        plannedDurationSeconds = saved.totalSeconds,
                        actualDurationSeconds = saved.totalSeconds,
                        status = "COMPLETED",
                    )
                }
                ServiceLocator.focusTimerStore.clearActive()
                _state.value = null
            } else {
                _state.value = saved
                if (saved.running) {
                    context.startForegroundService(Intent(context, FocusTimerService::class.java).setAction(ACTION_RESTORE))
                }
            }
        }
    }
}
