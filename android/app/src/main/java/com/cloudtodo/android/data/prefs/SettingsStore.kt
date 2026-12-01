package com.cloudtodo.android.data.prefs

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Application.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "cloudtodo_settings")

enum class AppearanceMode(val label: String) {
    LIGHT("浅色"),
    DARK("深色"),
    SYSTEM("跟随系统"),
}

/**
 * 偏好存储：服务器地址 / 登录令牌 / 排序方式 / 同步水位线 / 外观与提醒。
 * DataStore 委托按 Application 单例创建。
 */
class SettingsStore(private val application: Application) {

    companion object {
        /** 默认服务器地址：云端部署（必须 https:// 开头——http 会被服务端 301 重定向导致 POST 降级为 GET 而报 405） */
        const val DEFAULT_BASE_URL = "https://todo.codesue.dev/"

        private val KEY_BASE_URL = stringPreferencesKey("base_url")
        private val KEY_TOKEN = stringPreferencesKey("token")
        private val KEY_SORT = stringPreferencesKey("sort")
        private val KEY_SYNC_SINCE = stringPreferencesKey("sync_since")
        private val KEY_APPEARANCE = stringPreferencesKey("appearance")
        private val KEY_FONT_SCALE = floatPreferencesKey("font_scale")
        private val KEY_NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        private val KEY_ACCOUNT_EMAIL = stringPreferencesKey("account_email")
        private val KEY_ACCOUNT_NAME = stringPreferencesKey("account_name")
        private val KEY_LAST_SYNC = stringPreferencesKey("last_sync")
    }

    /** 服务器地址（以 / 结尾，供 Retrofit 直接使用） */
    val baseUrl: Flow<String> = application.settingsDataStore.data.map { prefs ->
        val raw = prefs[KEY_BASE_URL] ?: DEFAULT_BASE_URL
        if (raw.endsWith("/")) raw else "$raw/"
    }

    /** 登录令牌（空 = 未登录） */
    val token: Flow<String?> = application.settingsDataStore.data.map { it[KEY_TOKEN] }

    /** 排序方式（SortMode.name） */
    val sort: Flow<String> = application.settingsDataStore.data.map { it[KEY_SORT] ?: "SMART" }

    /** 增量同步水位线（服务端 serverTime；空字符串 = 下次全量拉取） */
    val syncSince: Flow<String> = application.settingsDataStore.data.map { it[KEY_SYNC_SINCE] ?: "" }

    val appearance: Flow<AppearanceMode> = application.settingsDataStore.data.map {
        AppearanceMode.entries.firstOrNull { mode -> mode.name == it[KEY_APPEARANCE] } ?: AppearanceMode.SYSTEM
    }

    val fontScale: Flow<Float> = application.settingsDataStore.data.map { it[KEY_FONT_SCALE] ?: 1f }

    val notificationsEnabled: Flow<Boolean> = application.settingsDataStore.data.map { it[KEY_NOTIFICATIONS] ?: true }

    val accountEmail: Flow<String> = application.settingsDataStore.data.map { it[KEY_ACCOUNT_EMAIL].orEmpty() }

    val accountName: Flow<String> = application.settingsDataStore.data.map { it[KEY_ACCOUNT_NAME].orEmpty() }

    val lastSync: Flow<String> = application.settingsDataStore.data.map { it[KEY_LAST_SYNC].orEmpty() }

    suspend fun setBaseUrl(url: String) {
        val normalized = com.cloudtodo.android.data.remote.ServerUrls.normalize(url)
        application.settingsDataStore.edit { it[KEY_BASE_URL] = normalized }
    }

    suspend fun setToken(token: String?) {
        application.settingsDataStore.edit {
            if (token.isNullOrBlank()) it.remove(KEY_TOKEN) else it[KEY_TOKEN] = token
        }
    }

    suspend fun setSort(sort: String) {
        application.settingsDataStore.edit { it[KEY_SORT] = sort }
    }

    suspend fun setSyncSince(since: String) {
        application.settingsDataStore.edit { it[KEY_SYNC_SINCE] = since }
    }

    suspend fun setAppearance(mode: AppearanceMode) {
        application.settingsDataStore.edit { it[KEY_APPEARANCE] = mode.name }
    }

    suspend fun setFontScale(scale: Float) {
        application.settingsDataStore.edit { it[KEY_FONT_SCALE] = scale.coerceIn(0.85f, 1.3f) }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        application.settingsDataStore.edit { it[KEY_NOTIFICATIONS] = enabled }
    }

    suspend fun setAccount(email: String, displayName: String) {
        application.settingsDataStore.edit {
            it[KEY_ACCOUNT_EMAIL] = email
            it[KEY_ACCOUNT_NAME] = displayName
        }
    }

    suspend fun setLastSync(text: String) {
        application.settingsDataStore.edit { it[KEY_LAST_SYNC] = text }
    }
}
