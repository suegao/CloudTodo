package com.cloudtodo.android

import android.app.Application
import com.cloudtodo.android.data.local.db.AppDatabase
import com.cloudtodo.android.data.prefs.FocusTimerStore
import com.cloudtodo.android.data.prefs.SettingsStore
import com.cloudtodo.android.data.remote.ApiService
import com.cloudtodo.android.data.remote.AuthInterceptor
import com.cloudtodo.android.data.remote.AuthCryptoClient
import com.cloudtodo.android.data.repository.TodoRepository
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

/**
 * 手工依赖容器：数据库 / 网络 / 仓库单例。
 * 修改服务器地址后调用 rebuildApi() 生效。
 */
object ServiceLocator {

    internal val networkJson = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    lateinit var application: Application
        private set

    internal val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 供 AuthInterceptor 同步读取的令牌（登录/登出时立即更新） */
    val tokenState = MutableStateFlow<String?>(null)

    /** 当前生效的服务器地址（以 / 结尾） */
    @Volatile
    private var currentBaseUrl: String = SettingsStore.DEFAULT_BASE_URL

    @Volatile
    private var apiInstance: ApiService? = null

    val settings: SettingsStore by lazy { SettingsStore(application) }
    val focusTimerStore: FocusTimerStore by lazy { FocusTimerStore(application) }
    val database: AppDatabase by lazy { AppDatabase.get(application) }

    val api: ApiService
        get() = apiInstance ?: synchronized(this) {
            apiInstance ?: buildApi().also { apiInstance = it }
        }

    /** 每次取当前 API 实例，避免切换服务器后仍使用旧地址获取公钥。 */
    fun authCryptoClient(): AuthCryptoClient = AuthCryptoClient(api, networkJson)

    val repository: TodoRepository by lazy {
        // 传 provider 而非实例：rebuildApi() 后仓库始终取当前 ApiService
        TodoRepository({ api }, { authCryptoClient() }, database, settings, application)
    }

    fun init(app: Application) {
        application = app
        // 跟踪令牌变化（Interceptor 同步读取）
        settings.token.onEach { tokenState.value = it }.launchIn(appScope)
        // 外观/提醒设置变化后立即生效；关闭提醒时清理旧闹钟由仓库设置入口处理。
        settings.notificationsEnabled.onEach {
            com.cloudtodo.android.reminder.ReminderScheduler.notificationsEnabled = it
        }.launchIn(appScope)
        // 跟踪服务器地址变化并重建 Retrofit
        settings.baseUrl
            .onEach { url ->
                if (url != currentBaseUrl) {
                    currentBaseUrl = url
                    rebuildApi()
                }
            }
            .launchIn(appScope)
    }

    @Synchronized
    fun rebuildApi() {
        apiInstance = buildApi()
    }

    /**
     * 立即切换 API 目标地址并重建 Retrofit（同步生效）。
     * 登录页修改地址后、发起登录请求前必须调用：否则首次登录仍会打到启动时的默认地址。
     * 地址持久化由 SettingsStore 负责（baseUrl 流变化时这里也会自动重建，幂等）。
     */
    @Synchronized
    fun useBaseUrl(url: String) {
        currentBaseUrl = url.trim().removeSuffix("/") + "/"
        rebuildApi()
    }

    private fun buildApi(): ApiService {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            // 跨境线路（云服务器在海外）首包可能较慢，建连超时放宽到 30s
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor(AuthInterceptor { tokenState.value })
            .addInterceptor(logging)
            .build()
        return Retrofit.Builder()
            .baseUrl(currentBaseUrl)
            .client(client)
            .addConverterFactory(networkJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ApiService::class.java)
    }
}
