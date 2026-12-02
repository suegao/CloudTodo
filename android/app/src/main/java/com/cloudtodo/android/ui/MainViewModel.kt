package com.cloudtodo.android.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cloudtodo.android.ServiceLocator
import com.cloudtodo.android.data.local.db.entity.AttachmentEntity
import com.cloudtodo.android.data.local.db.entity.FocusSessionEntity
import com.cloudtodo.android.data.local.db.entity.FolderEntity
import com.cloudtodo.android.data.local.db.entity.HabitCheckinEntity
import com.cloudtodo.android.data.local.db.entity.HabitEntity
import com.cloudtodo.android.data.local.db.entity.ListEntity
import com.cloudtodo.android.data.local.db.entity.StepEntity
import com.cloudtodo.android.data.local.db.entity.TagEntity
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.data.repository.SmartListCounts
import com.cloudtodo.android.data.prefs.ActiveFocusTimer
import com.cloudtodo.android.data.prefs.AppearanceMode
import com.cloudtodo.android.data.prefs.FocusDurations
import com.cloudtodo.android.data.prefs.SettingsStore
import com.cloudtodo.android.data.remote.dto.SmartParseDto
import com.cloudtodo.android.data.remote.ServerUrls
import com.cloudtodo.android.domain.model.FilterSpec
import com.cloudtodo.android.domain.model.SearchDateFilter
import com.cloudtodo.android.domain.model.TaskDraft
import com.cloudtodo.android.domain.model.TaskFilter
import com.cloudtodo.android.domain.model.TaskPriority
import com.cloudtodo.android.domain.model.effectivePriority
import com.cloudtodo.android.domain.model.isHighPriority
import com.cloudtodo.android.focus.FocusTimerService
import com.cloudtodo.android.reminder.ReminderScheduler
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

/** 排序方式 */
enum class SortMode(val label: String) {
    SMART("智能排序"),
    DUE("按截止日期"),
    IMPORTANCE("按重要性"),
    ALPHA("按名称"),
    CREATED("按创建时间"),
    MANUAL("手动排序"),
    ;

    companion object {
        fun fromKey(key: String?): SortMode = entries.firstOrNull { it.name == key } ?: SMART
    }
}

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
    val folders: List<FolderEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val tasks: List<TaskEntity> = emptyList(),
    val suggestions: List<TaskEntity> = emptyList(),
    /** 抽屉智能列表计数角标 */
    val counts: SmartListCounts = SmartListCounts(),
    /** 各标签的未完成任务数（侧边栏标签分区角标） */
    val tagCounts: Map<String, Int> = emptyMap(),
    val syncing: Boolean = false,
    val lastSyncText: String = "尚未同步",
    val storageType: String? = null,
    val sortMode: SortMode = SortMode.SMART,
    val message: String? = null,
    /** 当前 message 是否带「撤销」动作（软删除后可恢复） */
    val undoDelete: Boolean = false,
    val selectionMode: Boolean = false,
    val selectedTaskIds: Set<String> = emptySet(),
    /** 宽屏概览栏请求打开完整添加对话框 */
    val addRequest: Int = 0,
    val section: AppSection = AppSection.TASKS,
)

/**
 * 主 ViewModel：连接 Room 缓存与同步仓库。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = ServiceLocator.repository

    /** 最近一次软删除的任务 id（Snackbar「撤销」用，撤销后清空） */
    var lastDeletedId: String? = null
        private set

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

    /**
     * 「我的一天」面板数据：今日任务全集（含已完成），供宽屏右栏使用。
     * 紧凑屏的「我的一天」视图仍走 mainState.tasks（仅未完成），两路数据互不影响。
     */
    val myDayTasks: StateFlow<List<TaskEntity>> =
        repo.observeMyDayAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val habits: StateFlow<List<HabitEntity>> =
        repo.observeHabits().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val habitCheckins: StateFlow<List<HabitCheckinEntity>> =
        repo.observeHabitCheckins().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val focusSessions: StateFlow<List<FocusSessionEntity>> =
        repo.observeFocusSessions().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val focusTimer: StateFlow<ActiveFocusTimer?> = FocusTimerService.state
    val focusDurations: StateFlow<FocusDurations> =
        ServiceLocator.focusTimerStore.durations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusDurations())

    init {
        viewModelScope.launch {
            val loggedIn = repo.observeLoggedIn().first()
            _loginState.update { it.copy(checking = false, loggedIn = loggedIn) }
        }
        viewModelScope.launch {
            // 回填上次生效的服务器地址：登录页「设置自建服务器」展开时显示它，
            // 用户删空即表示要回到官方云端（见 submitAuth）
            val saved = ServiceLocator.settings.baseUrl.first()
            _loginState.update { st ->
                // 回填是异步的，若用户已经手动改过地址则不覆盖
                if (st.baseUrl == SettingsStore.DEFAULT_BASE_URL) st.copy(baseUrl = saved) else st
            }
        }
        viewModelScope.launch {
            repo.observeLoggedIn().collect { logged ->
                _loginState.update { it.copy(checking = false, loggedIn = logged) }
            }
        }
        viewModelScope.launch {
            combine(
                repo.observeLists(),
                repo.observeFolders(),
                _filter.flatMapLatest { repo.observeTasks(it) },
                repo.observeSuggestions(),
                repo.observeCounts(),
            ) { lists, folders, tasks, suggestions, counts ->
                _mainState.update {
                    it.copy(
                        lists = lists,
                        folders = folders,
                        tasks = applySort(tasks),
                        suggestions = suggestions,
                        counts = counts,
                    )
                }
            }.collect { /* 状态已在 transform 中更新 */ }
        }
        viewModelScope.launch {
            combine(repo.observeTags(), repo.observeTagCounts()) { tags, counts -> tags to counts }
                .collect { (tags, counts) ->
                    _mainState.update { it.copy(tags = tags, tagCounts = counts) }
                }
        }
        viewModelScope.launch {
            _filter.collect { f -> _mainState.update { it.copy(filter = f) } }
        }
        viewModelScope.launch {
            val sortKey = ServiceLocator.settings.sort.first()
            _mainState.update { it.copy(sortMode = SortMode.fromKey(sortKey)) }
        }
        viewModelScope.launch {
            repo.storageType()?.let { type ->
                _mainState.update { it.copy(storageType = type) }
            }
        }
        viewModelScope.launch { FocusTimerService.settleIfNeeded(getApplication()) }
    }

    /** 本地排序（与 Web 端一致的排序选项） */
    private fun applySort(tasks: List<TaskEntity>): List<TaskEntity> {
        return when (_mainState.value.sortMode) {
            SortMode.DUE -> tasks.sortedWith(compareBy({ it.dueDate == null }, { it.dueDate }, { it.dueTime ?: "99:99" }))
            SortMode.IMPORTANCE -> tasks.sortedWith(
                compareByDescending<TaskEntity> { it.isHighPriority }.thenByDescending { it.effectivePriority.ordinal },
            )
            SortMode.ALPHA -> tasks.sortedBy { it.title }
            SortMode.CREATED -> tasks.sortedBy { it.createdAt }
            SortMode.MANUAL -> tasks.sortedWith(compareBy({ it.sortOrder == null }, { it.sortOrder }, { it.id }))
            SortMode.SMART -> tasks.sortedWith(
                compareBy<TaskEntity> { it.completed }
                    .thenByDescending { it.isHighPriority }
                    .thenByDescending { it.effectivePriority.ordinal }
                    .thenBy { it.dueDate ?: "9999-99-99" }
                    .thenBy { it.dueTime ?: "99:99" }
                    .thenBy { it.sortOrder ?: Double.MAX_VALUE }
                    .thenBy { it.createdAt ?: "" }
                    .thenBy { it.id },
            )
        }
    }

    fun setSortMode(mode: SortMode) {
        _mainState.update { it.copy(sortMode = mode) }
        viewModelScope.launch {
            ServiceLocator.settings.setSort(mode.name)
            // 重新应用排序
            _mainState.update { s -> s.copy(tasks = applySort(s.tasks)) }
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
        // 地址框留空 = 回落到官方云端（用户删掉自己填的自建地址即表示要回官方）
        val normalized = runCatching { ServerUrls.normalize(s.baseUrl) }.getOrElse { e ->
            _loginState.update { it.copy(error = e.message ?: "服务器地址格式不正确") }
            return
        }
        viewModelScope.launch {
            _loginState.update { it.copy(loading = true, error = null) }
            // 关键：登录/注册请求必须打到用户填写的地址——先同步切换并持久化，
            // 否则首次登录仍用启动时的默认地址，必然「网络不可达」
            try {
                repo.setServerBaseUrl(normalized)
                ServiceLocator.useBaseUrl(normalized)
            } catch (e: Exception) {
                _loginState.update { it.copy(loading = false, error = e.message ?: "服务器地址切换失败") }
                return@launch
            }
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
                ServiceLocator.settings.setAccount(s.email, s.displayName)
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
        _mainState.update { it.copy(section = AppSection.TASKS, selectionMode = false, selectedTaskIds = emptySet()) }
    }

    fun setSection(section: AppSection) {
        _mainState.update { it.copy(section = section) }
        if (section != AppSection.TASKS) _selectedId.value = null
    }

    /* ---------------- 习惯 / 打卡 ---------------- */

    fun createHabit(name: String, icon: String?, color: String?) = launchRepo {
        repo.createHabit(name, icon, color)
    }

    fun updateHabit(id: String, name: String, icon: String?, color: String?, archived: Boolean) = launchRepo {
        repo.updateHabit(id, name, icon, color, archived)
    }

    fun toggleHabitCheckin(habitId: String) {
        val checked = habitCheckins.value.any { !it.deleted && it.habitId == habitId && it.checkinDate == DateUtils.today() && it.completed }
        launchRepo { repo.setHabitCheckin(habitId, DateUtils.today(), !checked) }
    }

    /* ---------------- 专注 ---------------- */

    fun startFocus(mode: String, taskId: String? = null, noiseEnabled: Boolean = false) {
        val minutes = when (mode) {
            "short" -> focusDurations.value.short
            "long" -> focusDurations.value.long
            else -> focusDurations.value.focus
        }
        FocusTimerService.start(getApplication(), mode, minutes * 60, taskId, noiseEnabled)
    }

    fun pauseFocus() = FocusTimerService.pause(getApplication())
    fun resumeFocus() = FocusTimerService.resume(getApplication())
    fun stopFocus() = FocusTimerService.stop(getApplication())
    fun discardFocus() = FocusTimerService.discard(getApplication())
    fun setFocusNoise(enabled: Boolean) = FocusTimerService.setNoise(getApplication(), enabled)

    fun saveFocusDurations(durations: FocusDurations) {
        viewModelScope.launch { ServiceLocator.focusTimerStore.saveDurations(durations) }
    }

    fun selectTask(id: String?) {
        _selectedId.value = id
    }

    /** 搜索标题与备注，并保留清单/标签/优先级/日期/完成状态筛选。 */
    fun search(keyword: String, includeCompleted: Boolean = false) {
        if (keyword.isBlank()) {
            setFilter(FilterSpec(TaskFilter.ALL))
        } else {
            setFilter(
                FilterSpec(
                    filter = TaskFilter.SEARCH,
                    keyword = keyword.trim(),
                    includeCompleted = includeCompleted,
                    searchListId = _filter.value.searchListId,
                    searchTagId = _filter.value.searchTagId,
                    searchPriority = _filter.value.searchPriority,
                    searchDate = _filter.value.searchDate,
                ),
            )
        }
    }

    fun updateSearchFilters(
        listId: String? = _filter.value.searchListId,
        tagId: String? = _filter.value.searchTagId,
        priority: TaskPriority? = _filter.value.searchPriority,
        date: SearchDateFilter? = _filter.value.searchDate,
    ) {
        setFilter(_filter.value.copy(searchListId = listId, searchTagId = tagId, searchPriority = priority, searchDate = date))
    }

    /* ---------------- 任务操作 ---------------- */

    fun createTask(title: String, listId: String? = null) {
        if (title.isBlank()) return
        viewModelScope.launch {
            // 仅在我的一天视图下创建时自动加入我的一天；其他视图需手动勾选
            val myDay = if (_filter.value.filter == TaskFilter.MY_DAY) DateUtils.today() else null
            repo.createTask(title, listId, myDay)
        }
    }

    /** 智能语法创建（chosenListId：对话框所选清单；prefill：日历点选预填，解析未覆盖时生效） */
    fun createTaskSmart(
        text: String,
        chosenListId: String? = null,
        prefillDueDate: String? = null,
        prefillDueTime: String? = null,
        prefillDueEndTime: String? = null,
        tagIds: List<String> = emptyList(),
    ) {
        if (text.isBlank()) return
        viewModelScope.launch {
            repo.createTaskSmart(text, chosenListId, prefillDueDate, prefillDueTime, prefillDueEndTime, tagIds)
        }
    }

    /**
     * 底部快速输入栏的一键创建：智能语法解析 + 继承当前视图的清单 / 标签，
     * 「我的一天」视图下自动加入我的一天（与 [createTask] 的兜底逻辑一致）。
     */
    fun quickCreate(text: String) {
        if (text.isBlank()) return
        val spec = _filter.value
        launchRepo {
            repo.createTaskSmart(
                text = text,
                chosenListId = if (spec.filter == TaskFilter.LIST) spec.listId else null,
                chosenTagIds = if (spec.filter == TaskFilter.TAG) listOfNotNull(spec.tagId) else emptyList(),
                myDay = if (spec.filter == TaskFilter.MY_DAY) DateUtils.today() else null,
            )
        }
    }

    fun parseSmart(text: String, onResult: (SmartParseDto) -> Unit) {
        if (text.isBlank()) {
            onResult(SmartParseDto())
            return
        }
        viewModelScope.launch { onResult(repo.parseSmart(text)) }
    }

    /** 完整添加：所有字段与步骤先写 Room dirty。 */
    fun createTask(draft: TaskDraft, steps: List<String> = emptyList(), tagNames: List<String> = emptyList()) {
        if (draft.title.isBlank()) return
        launchRepo {
            val myDay = if (draft.myDayDate == null && _filter.value.filter == TaskFilter.MY_DAY) DateUtils.today() else draft.myDayDate
            repo.saveTaskDraft(draft.copy(myDayDate = myDay), steps, tagNames = tagNames)
        }
    }

    fun updateTask(draft: TaskDraft) {
        if (draft.title.isBlank()) return
        launchRepo { repo.updateTaskDraft(draft) }
    }

    /** 普通创建（支持日历点选预填起止时间） */
    fun createTask(
        title: String,
        listId: String? = null,
        dueDate: String? = null,
        dueTime: String? = null,
        dueEndTime: String? = null,
        tagIds: List<String> = emptyList(),
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            // 仅在我的一天视图下创建时自动加入我的一天；其他视图需手动勾选
            val myDay = if (_filter.value.filter == TaskFilter.MY_DAY) DateUtils.today() else null
            if (dueDate == null && dueTime == null) {
                repo.createTask(title, listId, myDay, tagIds)
            } else {
                repo.createTaskDated(title, listId, myDay, dueDate, dueTime, dueEndTime, tagIds)
            }
        }
    }

    fun setTitle(id: String, title: String) = launchRepo { repo.setTitle(id, title) }
    fun setNotes(id: String, notes: String?) = launchRepo { repo.setNotes(id, notes) }
    fun setDueDate(id: String, due: String?) = launchRepo { repo.setDueDate(id, due) }
    fun rescheduleTask(id: String, due: String?) = launchRepo { repo.rescheduleTask(id, due) }
    fun setDueTime(id: String, time: String?) = launchRepo { repo.setDueTime(id, time) }
    fun setDueEndTime(id: String, time: String?) = launchRepo { repo.setDueEndTime(id, time) }
    fun setReminder(id: String, reminder: String?) = launchRepo { repo.setReminder(id, reminder) }
    fun setImportant(id: String, important: Boolean) = launchRepo { repo.setImportant(id, important) }
    fun setPriority(id: String, priority: TaskPriority) = launchRepo { repo.setPriority(id, priority) }
    fun setMyDay(id: String, myDay: String?) = launchRepo { repo.setMyDay(id, myDay) }
    fun setList(id: String, listId: String?) = launchRepo { repo.setList(id, listId) }
    fun setRepeat(id: String, repeatType: String, interval: Int) = launchRepo { repo.setRepeat(id, repeatType, interval) }
    fun setRepeatRule(id: String, type: String, interval: Int, weekdays: String?, day: Int?, until: String?, count: Int?) =
        launchRepo { repo.setRepeatRule(id, type, interval, weekdays, day, until, count) }
    fun setCompleted(id: String, completed: Boolean) = launchRepo { repo.setCompleted(id, completed) }
    fun deleteTask(id: String) {
        selectTask(null)
        // 记录待撤销的 id，Snackbar「撤销」可恢复（软删除天然支持）
        lastDeletedId = id
        _mainState.update { it.copy(message = "任务已删除", undoDelete = true) }
        launchRepo { repo.deleteTask(id) }
    }

    /** 撤销最近一次删除（Snackbar 动作） */
    fun undoDelete() {
        val id = lastDeletedId ?: return
        lastDeletedId = null
        _mainState.update { it.copy(message = null, undoDelete = false) }
        launchRepo { repo.restoreTask(id) }
    }
    fun restoreTask(id: String) = launchRepo { repo.restoreTask(id) }

    fun deleteTaskPermanent(id: String) {
        viewModelScope.launch {
            val ok = repo.deleteTaskPermanent(id)
            _mainState.update {
                it.copy(message = if (ok) "已彻底删除" else "已从回收站隐藏，联网后将完成彻底清除")
            }
        }
    }

    fun clearCompleted() = launchRepo { repo.clearCompleted() }

    /* ---------------- 批量选择（离线优先） ---------------- */

    fun requestAddTask() = _mainState.update { it.copy(addRequest = it.addRequest + 1) }

    fun enterSelectionMode() {
        if (_filter.value.filter == TaskFilter.TRASH) {
            _mainState.update { it.copy(message = "回收站请使用行内恢复或彻底删除") }
            return
        }
        _mainState.update { it.copy(selectionMode = true, selectedTaskIds = emptySet()) }
    }

    fun exitSelectionMode() = _mainState.update { it.copy(selectionMode = false, selectedTaskIds = emptySet()) }

    fun toggleTaskSelection(id: String) {
        _mainState.update { state ->
            val selected = state.selectedTaskIds.toMutableSet()
            if (!selected.add(id)) selected.remove(id)
            state.copy(selectedTaskIds = selected)
        }
    }

    fun selectAllVisible() {
        val ids = _mainState.value.tasks.map { it.id }.toSet()
        _mainState.update {
            it.copy(selectedTaskIds = if (it.selectedTaskIds.containsAll(ids)) emptySet() else ids)
        }
    }

    fun batchTasks(action: String, listId: String? = null, tagIds: List<String> = emptyList(), priority: TaskPriority? = null) {
        val ids = _mainState.value.selectedTaskIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repo.batchTasks(ids, action, listId, tagIds, priority)
            _mainState.update {
                it.copy(
                    selectionMode = false,
                    selectedTaskIds = emptySet(),
                    message = "已更新 ${ids.size} 个任务，联网后自动同步",
                )
            }
        }
    }

    fun moveTask(id: String, up: Boolean) {
        val ids = _mainState.value.tasks.map { it.id }
        viewModelScope.launch { repo.moveTask(id, ids, up) }
    }

    /* ---------------- 清单 / 分组 ---------------- */

    fun createList(name: String, folderId: String? = null, color: String? = null, icon: String? = null) =
        launchRepo { repo.createList(name, folderId, color, icon) }

    fun updateList(id: String, name: String, folderId: String?, color: String?, icon: String?) =
        launchRepo { repo.updateList(id, name, folderId, color, icon) }

    fun deleteList(id: String) {
        if (_filter.value.listId == id) setFilter(FilterSpec(TaskFilter.ALL))
        launchRepo { repo.deleteList(id) }
    }

    fun createFolder(name: String) = launchRepo { repo.createFolder(name) }
    fun renameFolder(id: String, name: String) = launchRepo { repo.renameFolder(id, name) }
    fun deleteFolder(id: String) = launchRepo { repo.deleteFolder(id) }

    /* ---------------- 标签 ---------------- */

    fun createTag(name: String) = launchRepo { repo.createTag(name) }
    fun renameTag(id: String, name: String) = launchRepo { repo.renameTag(id, name) }
    fun deleteTag(id: String) {
        if (_filter.value.tagId == id) setFilter(FilterSpec(TaskFilter.ALL))
        launchRepo { repo.deleteTag(id) }
    }

    fun setTaskTags(taskId: String, tagIds: List<String>) = launchRepo { repo.setTaskTags(taskId, tagIds) }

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
        if (_mainState.value.syncing) return
        viewModelScope.launch {
            _mainState.update { it.copy(syncing = true) }
            val result = repo.sync()
            val text = if (result.ok) {
                "已同步 ${DateUtils.formatClock()}" +
                    (if (result.conflicts > 0) "（${result.conflicts} 个冲突已按服务端解决）" else "")
            } else {
                "同步失败: ${result.error ?: "网络不可达"}"
            }
            if (result.ok) ServiceLocator.settings.setLastSync(text)
            _mainState.update {
                it.copy(
                    syncing = false,
                    lastSyncText = text,
                    message = if (!result.ok) text else it.message,
                )
            }
        }
    }

    /* ---------------- 设置 ---------------- */

    fun setAppearance(mode: AppearanceMode) {
        viewModelScope.launch { ServiceLocator.settings.setAppearance(mode) }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch { ServiceLocator.settings.setFontScale(scale) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { ReminderScheduler.setNotificationsEnabled(getApplication(), enabled) }
    }

    fun saveServer(url: String) {
        val normalized = runCatching { ServerUrls.normalize(url) }.getOrElse { e ->
            _mainState.update { it.copy(message = e.message ?: "服务器地址格式不正确") }
            return
        }
        viewModelScope.launch {
            val changed = repo.setServerBaseUrl(normalized)
            ServiceLocator.useBaseUrl(normalized)
            _mainState.update {
                it.copy(message = if (changed) "已切换服务器，本地数据已清空，请重新登录" else "服务器地址未变化，本地数据已保留")
            }
        }
    }

    fun consumeMessage() = _mainState.update { it.copy(message = null, undoDelete = false) }

    private fun launchRepo(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _mainState.update { it.copy(message = e.message ?: "操作失败") }
            }
        }
    }
}
