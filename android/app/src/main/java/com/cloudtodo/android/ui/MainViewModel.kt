package com.cloudtodo.android.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cloudtodo.android.ServiceLocator
import com.cloudtodo.android.data.local.db.entity.AttachmentEntity
import com.cloudtodo.android.data.local.db.entity.ListEntity
import com.cloudtodo.android.data.local.db.entity.StepEntity
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.data.prefs.SettingsStore
import com.cloudtodo.android.domain.model.FilterSpec
import com.cloudtodo.android.domain.model.TaskFilter
import com.cloudtodo.android.util.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class LoginUiState(
    val checking: Boolean = true,
    val loggedIn: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val baseUrl: String = SettingsStore.DEFAULT_BASE_URL,
    val email: String = "",
    val password: String = "",
    val displayName: String = "",
    val registerMode: Boolean = false,
)

data class MainUiState(
    val filter: FilterSpec = FilterSpec(),
    val lists: List<ListEntity> = emptyList(),
    val tasks: List<TaskEntity> = emptyList(),
    val syncing: Boolean = false,
    val lastSyncText: String = "尚未同步",
    val storageType: String? = null,
    val message: String? = null,
)

/**
 * 主 ViewModel：连接 Room 缓存与同步仓库。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = ServiceLocator.repository

    private val _loginState = MutableStateFlow(LoginUiState())
    val loginState: StateFlow<LoginUiState> = _loginState.asStateFlow()

    private val _mainState = MutableStateFlow(MainUiState())
    val mainState: StateFlow<MainUiState> = _mainState.asStateFlow()

    private val _filter = MutableStateFlow(FilterSpec())
    private val _selectedId = MutableStateFlow<String?>(null)
    val selectedId: StateFlow<String?> = _selectedId.asStateFlow()

    /** 详情页数据流 */
    val detailTask: StateFlow<TaskEntity?> =
        _selectedId.flatMapLatest { id -> if (id == null) flowOf(null) else repo.observeTask(id) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val detailSteps: StateFlow<List<StepEntity>> =
        _selectedId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repo.observeSteps(id) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detailAttachments: StateFlow<List<AttachmentEntity>> =
        _selectedId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repo.observeAttachments(id) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 附件下载完成后投递文件（供界面用 FileProvider 打开） */
    val downloadChannel = Channel<File>(Channel.BUFFERED)
    val downloadEvents: kotlinx.coroutines.flow.Flow<File> = downloadChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            val loggedIn = repo.observeLoggedIn().first()
            _loginState.update { it.copy(checking = false, loggedIn = loggedIn) }
        }
        viewModelScope.launch {
            repo.observeLoggedIn().collect { logged ->
                _loginState.update { it.copy(checking = false, loggedIn = logged) }
            }
        }
        viewModelScope.launch {
            combine(repo.observeLists(), _filter.flatMapLatest { repo.observeTasks(it) }) { lists, tasks ->
                lists to tasks
            }.collect { (lists, tasks) ->
                _mainState.update { it.copy(lists = lists, tasks = tasks) }
            }
        }
        viewModelScope.launch {
            _filter.collect { f -> _mainState.update { it.copy(filter = f) } }
        }
        viewModelScope.launch {
            repo.storageType()?.let { type ->
                _mainState.update { it.copy(storageType = type) }
            }
        }
    }

    /* ---------------- 认证 ---------------- */

    fun onEmailChange(v: String) = _loginState.update { it.copy(email = v, error = null) }
    fun onPasswordChange(v: String) = _loginState.update { it.copy(password = v, error = null) }
    fun onDisplayNameChange(v: String) = _loginState.update { it.copy(displayName = v, error = null) }
    fun onBaseUrlChange(v: String) = _loginState.update { it.copy(baseUrl = v) }
    fun toggleRegisterMode() = _loginState.update { it.copy(registerMode = !it.registerMode, error = null) }

    fun submitAuth() {
        val s = _loginState.value
        if (s.email.isBlank() || s.password.isBlank()) {
            _loginState.update { it.copy(error = "请输入邮箱和密码") }
            return
        }
        viewModelScope.launch {
            _loginState.update { it.copy(loading = true, error = null) }
            val result = if (s.registerMode) {
                repo.register(s.email, s.password, s.displayName)
            } else {
                repo.login(s.email, s.password)
            }
            _loginState.update { state ->
                result.fold(
                    onSuccess = { state.copy(loading = false, loggedIn = true, error = null) },
                    onFailure = { e -> state.copy(loading = false, error = e.message ?: "操作失败") },
                )
            }
            if (result.isSuccess) {
                repo.setServerBaseUrl(_loginState.value.baseUrl)
                syncNow()
                repo.storageType()?.let { t -> _mainState.update { st -> st.copy(storageType = t) } }
            }
        }
    }

    fun logout() {
        viewModelScope.launch { repo.logout() }
    }

    /* ---------------- 视图与选择 ---------------- */

    fun setFilter(filter: FilterSpec) {
        _filter.value = filter
    }

    fun selectTask(id: String?) {
        _selectedId.value = id
    }

    /* ---------------- 任务操作 ---------------- */

    fun createTask(title: String, listId: String? = null) {
        if (title.isBlank()) return
        viewModelScope.launch { repo.createTask(title, listId) }
    }

    fun setTitle(id: String, title: String) = launchRepo { repo.setTitle(id, title) }
    fun setNotes(id: String, notes: String) = launchRepo { repo.setNotes(id, notes) }
    fun setDueDate(id: String, due: String?) = launchRepo { repo.setDueDate(id, due) }
    fun setReminder(id: String, reminder: String?) = launchRepo { repo.setReminder(id, reminder) }
    fun setImportant(id: String, important: Boolean) = launchRepo { repo.setImportant(id, important) }
    fun setMyDay(id: String, myDay: String?) = launchRepo { repo.setMyDay(id, myDay) }
    fun setList(id: String, listId: String?) = launchRepo { repo.setList(id, listId) }
    fun setRepeat(id: String, repeatType: String, interval: Int) = launchRepo { repo.setRepeat(id, repeatType, interval) }
    fun setCompleted(id: String, completed: Boolean) = launchRepo { repo.setCompleted(id, completed) }
    fun deleteTask(id: String) {
        selectTask(null)
        launchRepo { repo.deleteTask(id) }
    }

    fun clearCompleted() = launchRepo { repo.clearCompleted() }

    fun createList(name: String) = launchRepo { repo.createList(name) }
    fun renameList(id: String, name: String) = launchRepo { repo.renameList(id, name) }
    fun deleteList(id: String) {
        if (_filter.value.listId == id) setFilter(FilterSpec(TaskFilter.ALL))
        launchRepo { repo.deleteList(id) }
    }

    /* ---------------- 步骤 ---------------- */

    fun addStep(taskId: String, title: String) = launchRepo { repo.addStep(taskId, title) }
    fun setStepCompleted(stepId: String, completed: Boolean) = launchRepo { repo.setStepCompleted(stepId, completed) }
    fun deleteStep(stepId: String) = launchRepo { repo.deleteStep(stepId) }

    /* ---------------- 附件 ---------------- */

    fun uploadAttachment(taskId: String, uri: Uri) {
        viewModelScope.launch {
            val result = repo.uploadAttachment(taskId, uri)
            _mainState.update {
                it.copy(message = result.fold(
                    onSuccess = { dto -> "已上传 ${dto.name}" },
                    onFailure = { e -> "上传失败: ${e.message}" },
                ))
            }
        }
    }

    fun downloadAttachment(attachmentId: String) {
        viewModelScope.launch {
            val result = repo.downloadAttachment(attachmentId)
            result.fold(
                onSuccess = { downloadChannel.send(it) },
                onFailure = { _mainState.update { s -> s.copy(message = "下载失败: ${it.message}") } },
            )
        }
    }

    fun deleteAttachment(attachmentId: String) = launchRepo {
        repo.deleteAttachment(attachmentId)
    }

    /* ---------------- 同步 ---------------- */

    fun syncNow() {
        viewModelScope.launch {
            _mainState.update { it.copy(syncing = true) }
            val result = repo.sync()
            _mainState.update {
                it.copy(
                    syncing = false,
                    lastSyncText = if (result.ok) {
                        "已同步 ${DateUtils.formatClock()}" +
                            (if (result.conflicts > 0) "（${result.conflicts} 个冲突已按服务端解决）" else "")
                    } else {
                        "同步失败: ${result.error ?: "网络不可达"}"
                    },
                    message = if (!result.ok) "同步失败: ${result.error ?: "网络不可达"}" else it.message,
                )
            }
        }
    }

    fun consumeMessage() = _mainState.update { it.copy(message = null) }

    private fun launchRepo(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
