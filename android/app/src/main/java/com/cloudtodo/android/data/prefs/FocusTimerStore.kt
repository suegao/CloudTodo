package com.cloudtodo.android.data.prefs

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Application.focusTimerDataStore: DataStore<Preferences> by preferencesDataStore(name = "cloudtodo_focus_timer")

@Serializable
data class ActiveFocusTimer(
    val mode: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val running: Boolean,
    val endAtMillis: Long? = null,
    val startedAt: String? = null,
    val focusDate: String,
    val taskId: String? = null,
    val noiseEnabled: Boolean = false,
)

@Serializable
data class FocusDurations(
    val focus: Int = 25,
    val short: Int = 5,
    val long: Int = 15,
)

/** 活动计时器与时长设置；只保存在当前设备，不参与云同步。 */
class FocusTimerStore(private val application: Application) {

    private val json = Json { ignoreUnknownKeys = true }
    private val keyActive = stringPreferencesKey("active_timer")
    private val keyFocus = intPreferencesKey("focus_minutes")
    private val keyShort = intPreferencesKey("short_minutes")
    private val keyLong = intPreferencesKey("long_minutes")

    val activeTimer: Flow<ActiveFocusTimer?> = application.focusTimerDataStore.data.map { prefs ->
        prefs[keyActive]?.let { runCatching { json.decodeFromString<ActiveFocusTimer>(it) }.getOrNull() }
    }

    val durations: Flow<FocusDurations> = application.focusTimerDataStore.data.map { prefs ->
        FocusDurations(
            focus = (prefs[keyFocus] ?: 25).coerceIn(1, 120),
            short = (prefs[keyShort] ?: 5).coerceIn(1, 120),
            long = (prefs[keyLong] ?: 15).coerceIn(1, 120),
        )
    }

    suspend fun saveActive(timer: ActiveFocusTimer) {
        application.focusTimerDataStore.edit { it[keyActive] = json.encodeToString(timer) }
    }

    suspend fun clearActive() {
        application.focusTimerDataStore.edit { it.remove(keyActive) }
    }

    suspend fun saveDurations(durations: FocusDurations) {
        application.focusTimerDataStore.edit {
            it[keyFocus] = durations.focus.coerceIn(1, 120)
            it[keyShort] = durations.short.coerceIn(1, 120)
            it[keyLong] = durations.long.coerceIn(1, 120)
        }
    }
}
