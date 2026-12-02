package com.cloudtodo.android.data.repository

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.cloudtodo.android.data.local.db.AppDatabase
import com.cloudtodo.android.data.local.db.entity.AttachmentEntity
import com.cloudtodo.android.data.local.db.entity.FocusSessionEntity
import com.cloudtodo.android.data.local.db.entity.FolderEntity
import com.cloudtodo.android.data.local.db.entity.HabitCheckinEntity
import com.cloudtodo.android.data.local.db.entity.HabitEntity
import com.cloudtodo.android.data.local.db.entity.ListEntity
import com.cloudtodo.android.data.local.db.entity.StepEntity
import com.cloudtodo.android.data.local.db.entity.TagEntity
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.data.prefs.SettingsStore
import com.cloudtodo.android.data.remote.ApiService
import com.cloudtodo.android.data.remote.AuthCryptoClient
import com.cloudtodo.android.data.remote.ServerSwitchPolicy
import com.cloudtodo.android.data.remote.ServerUrls
import com.cloudtodo.android.data.remote.dto.ApiErrorDto
import com.cloudtodo.android.data.remote.dto.AttachmentDto
import com.cloudtodo.android.data.remote.dto.AuthRequest
import com.cloudtodo.android.data.remote.dto.BatchTaskRequest
import com.cloudtodo.android.data.remote.dto.FolderDto
import com.cloudtodo.android.data.remote.dto.ListDto
import com.cloudtodo.android.data.remote.dto.SmartParseDto
import com.cloudtodo.android.data.remote.dto.SmartParseRequest
import com.cloudtodo.android.data.remote.dto.StepDto
import com.cloudtodo.android.data.remote.dto.SyncChangesDto
import com.cloudtodo.android.data.remote.dto.SyncPushDto
import com.cloudtodo.android.data.remote.dto.TagDto
import com.cloudtodo.android.data.remote.dto.TaskDto
import com.cloudtodo.android.domain.model.FilterSpec
import com.cloudtodo.android.domain.model.HabitCheckinId
import com.cloudtodo.android.domain.model.RepeatRules
import com.cloudtodo.android.domain.model.SearchDateFilter
import com.cloudtodo.android.domain.model.TaskDraft
import com.cloudtodo.android.domain.model.TaskFilter
import com.cloudtodo.android.domain.model.TaskPriority
import com.cloudtodo.android.domain.model.effectivePriority
import com.cloudtodo.android.domain.model.isHighPriority
import com.cloudtodo.android.focus.FocusTimerService
import com.cloudtodo.android.reminder.ReminderScheduler
import com.cloudtodo.android.sync.SyncScheduler
import com.cloudtodo.android.sync.SyncWaterlinePolicy
import com.cloudtodo.android.util.DateUtils
import com.cloudtodo.android.util.SmartParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.File
import java.util.UUID

/** 一次同步的结果（供界面展示同步状态/冲突数） */
data class SyncResult(
    val ok: Boolean,
    val conflicts: Int = 0,
    val error: String? = null,
)

/** 抽屉智能列表计数角标 */
data class SmartListCounts(
    val myDay: Int = 0,
    val important: Int = 0,
    val completed: Int = 0,
    val trash: Int = 0,
)

/**
 * 仓库层：Room 本地缓存 + REST/同步协议。
 * 本地修改一律先落库（打 dirty 标记 + updatedAt 水位）再触发后台推送；
 * 拉取按 LWW 合并：本地有未推送修改且不旧于服务端时保留本地，否则以服务端为准。
 *
 * @param apiProvider 每次访问时取当前 ApiService——登录页切换地址会重建 Retrofit 实例，
 *   不能在构造时固化引用（否则重建后仍打到旧地址）
 */
class TodoRepository(
    private val apiProvider: () -> ApiService,
    private val authCryptoProvider: () -> AuthCryptoClient,
    private val db: AppDatabase,
    private val settings: SettingsStore,
    private val application: Context,
) {

    private val api: ApiService get() = apiProvider()

    private val jsonLenient = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    /* ---------------- 观察流 ---------------- */

    fun observeLoggedIn(): Flow<Boolean> = settings.token.map { !it.isNullOrBlank() }

    fun observeLists(): Flow<List<ListEntity>> =
        db.listDao().observeAll().map { lists ->
            lists.filter { !it.deleted }.sortedWith(compareBy({ it.createdAt ?: "" }, { it.id }))
        }

    fun observeTags(): Flow<List<TagEntity>> =
        db.tagDao().observeAll().map { tags ->
            tags.filter { !it.deleted }.sortedWith(compareBy({ it.createdAt ?: "" }, { it.id }))
        }

    fun observeFolders(): Flow<List<FolderEntity>> =
        db.folderDao().observeAll().map { folders ->
            folders.filter { !it.deleted }
                .sortedWith(compareBy({ it.sortOrder ?: Int.MAX_VALUE }, { it.createdAt ?: "" }, { it.id }))
        }

    /** 按视图过滤任务（日历视图返回全部有截止日期的任务，含已完成，由界面按月/周筛选） */
    fun observeTasks(spec: FilterSpec): Flow<List<TaskEntity>> =
        db.taskDao().observeAll().map { all -> all.filter { matchesSpec(it, spec) } }

    fun observeSuggestions(): Flow<List<TaskEntity>> =
        db.taskDao().observeAll().map { all ->
            val today = DateUtils.today()
            all.filter { task ->
                !task.deleted && !task.purged && !task.completed &&
                    (task.myDayDate == null || task.myDayDate > today) &&
                    (task.isHighPriority || (!task.dueDate.isNullOrBlank() && task.dueDate <= today))
            }
        }

    /**
     * 今日任务全集（**含已完成**、未删除）：我的一天日期 ≤ 今天，或截止日期 ≤ 今天。
     * 供宽屏右栏「我的一天」面板使用（进度统计需要完成态；matchesSpec 的 MY_DAY
     * 分支硬编码排除已完成，故不能直接复用 observeTasks）。
     */
    fun observeMyDayAll(): Flow<List<TaskEntity>> =
        db.taskDao().observeAll().map { all ->
            val today = DateUtils.today()
            all.filter { task ->
                !task.deleted && !task.purged &&
                    ((!task.myDayDate.isNullOrBlank() && task.myDayDate <= today) ||
                        (!task.dueDate.isNullOrBlank() && task.dueDate <= today))
            }
        }

    /** 智能列表计数（我的一天 / 重要 / 已完成 / 回收站） */
    fun observeCounts(): Flow<SmartListCounts> =
        db.taskDao().observeAll().map { all ->
            val today = DateUtils.today()
            val live = all.filter { !it.deleted && !it.purged }
            SmartListCounts(
                myDay = live.count {
                    !it.completed && ((it.myDayDate != null && it.myDayDate <= today) ||
                        (!it.dueDate.isNullOrBlank() && it.dueDate <= today))
                },
                important = live.count { !it.completed && it.isHighPriority },
                completed = live.count { it.completed },
                trash = all.count { it.deleted && !it.purged },
            )
        }

    /** 各标签的未完成任务数（侧边栏标签分区角标） */
    fun observeTagCounts(): Flow<Map<String, Int>> =
        db.taskDao().observeAll().map { all ->
            val live = all.filter { !it.deleted && !it.purged && !it.completed }
            val counts = HashMap<String, Int>()
            live.forEach { task ->
                task.tagIds.forEach { gid -> counts[gid] = (counts[gid] ?: 0) + 1 }
            }
            counts
        }

    fun observeTask(id: String): Flow<TaskEntity?> = db.taskDao().observeById(id)
    fun observeSteps(taskId: String): Flow<List<StepEntity>> = db.stepDao().observeByTask(taskId)
    fun observeAttachments(taskId: String): Flow<List<AttachmentEntity>> = db.attachmentDao().observeByTask(taskId)
    fun observeHabits(): Flow<List<HabitEntity>> = db.habitDao().observeAll()
    fun observeHabitCheckins(): Flow<List<HabitCheckinEntity>> = db.habitCheckinDao().observeAll()
    fun observeFocusSessions(): Flow<List<FocusSessionEntity>> = db.focusSessionDao().observeAll()

    private fun matchesSpec(task: TaskEntity, spec: FilterSpec): Boolean {
        val today = DateUtils.today()
        return when (spec.filter) {
            TaskFilter.TRASH -> task.deleted && !task.purged
            TaskFilter.MY_DAY -> !task.deleted && !task.purged && !task.completed &&
                ((task.myDayDate != null && task.myDayDate <= today) ||
                    (!task.dueDate.isNullOrBlank() && task.dueDate <= today))
            TaskFilter.IMPORTANT -> !task.deleted && !task.purged && !task.completed && task.isHighPriority
            TaskFilter.PLANNED -> !task.deleted && !task.purged && !task.completed && !task.dueDate.isNullOrBlank()
            TaskFilter.CALENDAR -> !task.deleted && !task.purged && !task.dueDate.isNullOrBlank()
            TaskFilter.ALL -> !task.deleted && !task.purged && !task.completed
            TaskFilter.COMPLETED -> !task.deleted && !task.purged && task.completed
            TaskFilter.LIST -> !task.deleted && !task.purged && !task.completed && task.listId == spec.listId
            TaskFilter.TAG -> !task.deleted && !task.purged && !task.completed && task.tagIds.contains(spec.tagId)
            TaskFilter.SEARCH -> !task.deleted && !task.purged && matchesSearch(task, spec, today)
        }
    }

    private fun matchesSearch(task: TaskEntity, spec: FilterSpec, today: String): Boolean {
        if (!spec.includeCompleted && task.completed) return false
        if (!task.title.contains(spec.keyword.trim(), ignoreCase = true) &&
            !task.notes.orEmpty().contains(spec.keyword.trim(), ignoreCase = true)
        ) return false
        if (spec.searchListId != null && task.listId != spec.searchListId) return false
        if (spec.searchTagId != null && !task.tagIds.contains(spec.searchTagId)) return false
        if (spec.searchPriority != null && task.effectivePriority != spec.searchPriority) return false
        return when (spec.searchDate) {
            SearchDateFilter.OVERDUE -> DateUtils.isOverdue(task.dueDate, today)
            SearchDateFilter.TODAY -> task.dueDate == today
            SearchDateFilter.WEEK -> !task.dueDate.isNullOrBlank() &&
                task.dueDate!! >= today && task.dueDate!! <= DateUtils.plusDays(today, 7)
            null -> true
        }
    }

    /* ---------------- 认证 ---------------- */

    suspend fun login(email: String, password: String): Result<Unit> = try {
        val auth = AuthRequest(email = email, password = password)
        val encrypted = authCryptoProvider().encryptOrNullIfDisabled(auth, AuthCryptoClient.AUTH_PATH_LOGIN)
        val resp = if (encrypted != null) api.login(encrypted) else api.loginPlain(auth)
        require(resp.token.isNotBlank()) { "登录响应缺少令牌" }
        resetLocalData()
        settings.setToken(resp.token)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(Exception(errorMessage(e)))
    }

    suspend fun register(email: String, password: String, displayName: String): Result<Unit> = try {
        val auth = AuthRequest(email = email, password = password, displayName = displayName)
        val encrypted = authCryptoProvider().encryptOrNullIfDisabled(auth, AuthCryptoClient.AUTH_PATH_REGISTER)
        val resp = if (encrypted != null) api.register(encrypted) else api.registerPlain(auth)
        require(resp.token.isNotBlank()) { "注册响应缺少令牌" }
        resetLocalData()
        settings.setToken(resp.token)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(Exception(errorMessage(e)))
    }

    suspend fun logout() {
        settings.setToken(null)
        settings.setSyncSince("")
        resetLocalData()
    }

    suspend fun setServerBaseUrl(url: String): Boolean {
        val normalized = ServerUrls.normalize(url)
        val current = settings.baseUrl.firstOrNull() ?: SettingsStore.DEFAULT_BASE_URL
        if (!ServerSwitchPolicy.shouldResetData(current, normalized)) return false

        // 先停掉同步与旧闹钟，再清 Room/dirty，避免旧服务器数据被推到新服务器。
        settings.setToken(null)
        settings.setAccount("", "")
        settings.setLastSync("")
        resetLocalData()
        settings.setBaseUrl(normalized)
        return true
    }

    /** 存储模式（LOCAL / MINIO），网络不可达时返回 null */
    suspend fun storageType(): String? = try {
        api.storageInfo().storageType
    } catch (e: Exception) {
        null
    }

    /** 登出 / 换号：清空本地缓存与同步水位 */
    private suspend fun resetLocalData() {
        FocusTimerService.resetLocal(application)
        ReminderScheduler.cancelAllKnown(application)
        db.taskDao().deleteAll()
        db.listDao().deleteAll()
        db.folderDao().deleteAll()
        db.tagDao().deleteAll()
        db.stepDao().deleteAll()
        db.attachmentDao().deleteAll()
        db.habitDao().deleteAll()
        db.habitCheckinDao().deleteAll()
        db.focusSessionDao().deleteAll()
        settings.setSyncSince("")
    }

    /* ---------------- 任务：本地修改（dirty + 推送） ---------------- */

    suspend fun createTask(title: String, listId: String?, myDay: String?, tagIds: List<String> = emptyList()) {
        val task = TaskEntity(
            id = UUID.randomUUID().toString(),
            listId = listId,
            title = title,
            myDayDate = myDay,
            tagIds = tagIds.distinct(),
            dirty = true,
            createdAt = DateUtils.nowIso(),
            updatedAt = DateUtils.nowIso(),
        )
        db.taskDao().upsert(task)
        requestSync()
    }

    /** 带日期/起止时间的创建（日历点选新建入口） */
    suspend fun createTaskDated(
        title: String,
        listId: String?,
        myDay: String?,
        dueDate: String?,
        dueTime: String?,
        dueEndTime: String?,
        tagIds: List<String> = emptyList(),
    ) {
        val task = TaskEntity(
            id = UUID.randomUUID().toString(),
            listId = listId,
            title = title,
            myDayDate = myDay,
            dueDate = dueDate,
            dueTime = dueTime,
            dueEndTime = dueEndTime,
            tagIds = tagIds.distinct(),
            dirty = true,
            createdAt = DateUtils.nowIso(),
            updatedAt = DateUtils.nowIso(),
        )
        db.taskDao().upsert(task)
        requestSync()
    }

    /** 解析预览：新返回直接使用 tokens；旧返回用本地 tokens 补齐，网络慢时回退本地。 */
    suspend fun parseSmart(text: String): SmartParseDto {
        val parsed = try {
            kotlinx.coroutines.withTimeoutOrNull(1800) { api.parseSmart(SmartParseRequest(text)) }
        } catch (e: Exception) {
            null
        } ?: SmartParser.parse(text)
        val local = SmartParser.parse(text)
        // 旧服务端可能把裸 3 点解析为 03:00；客户端统一按待办语境纠正为 15:00。
        val normalized = if (local.tokens.any { it.type == "TIME" } && local.dueTime != null) {
            parsed.copy(dueTime = local.dueTime)
        } else {
            parsed
        }
        return if (normalized.tokens.isEmpty()) normalized.copy(tokens = local.tokens) else normalized
    }

    /**
     * 智能语法创建：优先服务端 parse-smart，离线时回退本地解析。
     * @param chosenListId 对话框内选择的清单（解析未覆盖 #清单 时生效）
     * @param prefillDueDate 日历点选预填的日期 / 时间 / 结束时间（解析未覆盖时生效）
     * @param myDay 兜底加入「我的一天」的日期（解析未覆盖且调用方处于我的一天视图时传入）
     */
    suspend fun createTaskSmart(
        text: String,
        chosenListId: String? = null,
        prefillDueDate: String? = null,
        prefillDueTime: String? = null,
        prefillDueEndTime: String? = null,
        chosenTagIds: List<String> = emptyList(),
        myDay: String? = null,
    ) {
        val parsed = parseSmart(text)
        val parsedListId = parsed.listName?.let { name ->
            db.listDao().observeAll() // 取一次本地清单按名称匹配
                .firstOrNull()?.find { it.name == name && !it.deleted }?.id
        }
        val listId = parsedListId ?: chosenListId
        // 标签：按名称匹配本地标签，未命中则新建（与 Web 端「未命中自动新建」一致）
        val tagIds = mutableListOf<String>()
        parsed.tagNames.forEach { name ->
            val existing = db.tagDao().observeAll().firstOrNull()
                ?.firstOrNull { it.name == name && !it.deleted }
            val id = existing?.id ?: run {
                val newId = UUID.randomUUID().toString()
                db.tagDao().upsert(
                    TagEntity(
                        id = newId,
                        name = name,
                        dirty = true,
                        createdAt = DateUtils.nowIso(),
                        updatedAt = DateUtils.nowIso(),
                    ),
                )
                newId
            }
            if (id !in tagIds) tagIds.add(id)
        }
        // 对话框里勾选的标签与语法解析出的标签合并
        chosenTagIds.forEach { if (it !in tagIds) tagIds.add(it) }
        val now = DateUtils.nowIso()
        val priority = TaskPriority.from(parsed.priority, parsed.important)
        saveTaskDraft(
            TaskDraft(
                title = parsed.title.ifBlank { text },
                listId = listId,
                dueDate = parsed.dueDate ?: prefillDueDate,
                dueTime = parsed.dueTime ?: prefillDueTime.takeIf { parsed.dueDate == null || prefillDueDate != null },
                dueEndTime = prefillDueEndTime?.takeIf { parsed.dueTime == null && prefillDueDate != null },
                priority = priority,
                myDayDate = if (parsed.myDay) DateUtils.today() else myDay,
                repeatType = parsed.repeatType ?: "NONE",
                repeatInterval = parsed.repeatInterval,
                repeatWeekdays = parsed.repeatWeekdays,
                repeatDayOfMonth = parsed.repeatDayOfMonth,
                repeatUntil = parsed.repeatUntil,
                repeatCount = parsed.repeatCount,
                repeatOccurrence = parsed.repeatOccurrence,
                tagIds = tagIds,
            ),
            emptyList(),
            now = now,
        )
    }

    /** 完整草稿落库（含步骤）；dirty 队列是离线优先的唯一入口。 */
    suspend fun saveTaskDraft(
        draft: TaskDraft,
        stepTitles: List<String> = emptyList(),
        now: String = DateUtils.nowIso(),
        tagNames: List<String> = emptyList(),
    ) {
        require(draft.title.isNotBlank()) { "任务标题不能为空" }
        // 必须先校验完整重复规则，再创建标签/任务，任何非法值都不能落 dirty。
        val repeat = RepeatRules.validate(
            draft.repeatType,
            draft.repeatInterval,
            draft.repeatWeekdays,
            draft.repeatDayOfMonth,
            draft.repeatUntil,
            draft.repeatCount,
            draft.repeatOccurrence,
        )
        val resolvedTags = draft.tagIds.toMutableList()
        tagNames.map(String::trim).filter { it.isNotEmpty() }.distinct().forEach { name ->
            val existing = db.tagDao().observeAll().firstOrNull().orEmpty()
                .firstOrNull { !it.deleted && it.name == name }
            val id = existing?.id ?: UUID.randomUUID().toString()
            if (existing == null) {
                db.tagDao().upsert(TagEntity(id = id, name = name, dirty = true, createdAt = now, updatedAt = now))
            }
            if (id !in resolvedTags) resolvedTags += id
        }
        val id = draft.id.ifBlank { UUID.randomUUID().toString() }
        val existing = db.taskDao().getById(id)
        val priority = draft.priority
        val task = TaskEntity(
            id = id,
            listId = draft.listId,
            title = draft.title.trim(),
            notes = draft.notes?.trim()?.takeIf { it.isNotEmpty() },
            dueDate = draft.dueDate,
            dueTime = draft.dueTime,
            dueEndTime = draft.dueEndTime,
            reminderAt = draft.reminderAt,
            important = priority == TaskPriority.HIGH,
            priority = priority.name,
            myDayDate = draft.myDayDate,
            completed = existing?.completed ?: false,
            repeatType = repeat.type,
            repeatInterval = repeat.interval,
            repeatWeekdays = repeat.weekdays,
            repeatDayOfMonth = repeat.dayOfMonth,
            repeatUntil = repeat.until,
            repeatCount = repeat.count,
            repeatOccurrence = repeat.occurrence,
            sortOrder = existing?.sortOrder,
            tagIds = resolvedTags.distinct(),
            deleted = existing?.deleted ?: false,
            purged = existing?.purged ?: false,
            dirty = true,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        db.taskDao().upsert(task)
        stepTitles.map(String::trim).filter { it.isNotEmpty() }.forEachIndexed { index, title ->
            db.stepDao().upsert(
                StepEntity(
                    id = UUID.randomUUID().toString(),
                    taskId = id,
                    title = title,
                    sortOrder = index * 10,
                    dirty = true,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
        scheduleReminderFor(task)
        requestSync()
    }

    suspend fun setTitle(id: String, title: String) =
        mutateTask(id) { it.copy(title = title) }

    suspend fun setNotes(id: String, notes: String?) =
        mutateTask(id) { it.copy(notes = notes) }

    suspend fun setDueDate(id: String, due: String?) =
        mutateTask(id) { it.copy(dueDate = due) }

    suspend fun rescheduleTask(id: String, due: String?) = mutateTask(id) {
        it.copy(dueDate = due, dueTime = if (due == null) null else it.dueTime, dueEndTime = if (due == null) null else it.dueEndTime)
    }

    suspend fun setDueTime(id: String, time: String?) =
        mutateTask(id) { it.copy(dueTime = time) }

    suspend fun setDueEndTime(id: String, time: String?) =
        mutateTask(id) { it.copy(dueEndTime = time) }

    suspend fun setReminder(id: String, reminder: String?) {
        val task = mutateTask(id) { it.copy(reminderAt = reminder) } ?: return
        ReminderScheduler.scheduleOrCancel(application, task.id, task.title, task.reminderAt)
    }

    suspend fun setImportant(id: String, important: Boolean) = mutateTask(id) {
        it.copy(important = important, priority = if (important) TaskPriority.HIGH.name else TaskPriority.NONE.name)
    }

    suspend fun setPriority(id: String, priority: TaskPriority) = mutateTask(id) {
        it.copy(priority = priority.name, important = priority == TaskPriority.HIGH)
    }

    suspend fun setMyDay(id: String, myDay: String?) =
        mutateTask(id) { it.copy(myDayDate = myDay) }

    suspend fun setList(id: String, listId: String?) =
        mutateTask(id) { it.copy(listId = listId) }

    suspend fun setRepeat(id: String, repeatType: String, interval: Int) {
        val task = db.taskDao().getById(id) ?: return
        val rule = RepeatRules.validate(
            repeatType,
            interval,
            task.repeatWeekdays.takeIf { repeatType == "WEEKLY" },
            task.repeatDayOfMonth.takeIf { repeatType == "MONTHLY" },
            task.repeatUntil,
            task.repeatCount,
            task.repeatOccurrence,
        )
        mutateTask(id) {
            it.copy(
                repeatType = rule.type,
                repeatInterval = rule.interval,
                repeatWeekdays = rule.weekdays,
                repeatDayOfMonth = rule.dayOfMonth,
                repeatUntil = rule.until,
                repeatCount = rule.count,
                repeatOccurrence = rule.occurrence,
            )
        }
    }

    suspend fun setRepeatRule(
        id: String,
        repeatType: String,
        interval: Int,
        weekdays: String?,
        dayOfMonth: Int?,
        until: String?,
        count: Int?,
    ) {
        val task = db.taskDao().getById(id) ?: return
        val rule = RepeatRules.validate(repeatType, interval, weekdays, dayOfMonth, until, count, task.repeatOccurrence)
        mutateTask(id) {
            it.copy(
                repeatType = rule.type,
                repeatInterval = rule.interval,
                repeatWeekdays = rule.weekdays,
                repeatDayOfMonth = rule.dayOfMonth,
                repeatUntil = rule.until,
                repeatCount = rule.count,
                repeatOccurrence = rule.occurrence,
            )
        }
    }

    suspend fun updateTaskDraft(draft: TaskDraft) = saveTaskDraft(draft)

    /** 完成/重开统一先落 dirty；重复任务的下一次由 sync push 在服务端生成，再 pull 合并。 */
    suspend fun setCompleted(id: String, completed: Boolean) {
        val updated = mutateTask(id) { it.copy(completed = completed) }
        if (updated != null) {
            if (completed) ReminderScheduler.cancel(application, id) else scheduleReminderFor(updated)
        }
    }

    suspend fun deleteTask(id: String) {
        val updated = mutateTask(id) { it.copy(deleted = true) }
        if (updated != null) ReminderScheduler.cancel(application, id)
    }

    suspend fun restoreTask(id: String) {
        val updated = mutateTask(id) { it.copy(deleted = false) }
        if (updated != null) scheduleReminderFor(updated)
    }

    /** 彻底清除：记录 purged 并同步；离线也先写 dirty，界面立即从回收站隐藏。 */
    suspend fun deleteTaskPermanent(id: String): Boolean = try {
        val local = db.taskDao().getById(id)
        if (local != null && !local.purged) {
            db.taskDao().upsert(
                local.copy(deleted = true, purged = true, dirty = true, updatedAt = DateUtils.nowIso()),
            )
            ReminderScheduler.cancel(application, id)
        }
        val resp = api.purgeTask(id)
        if (resp.isSuccessful) {
            db.taskDao().getById(id)?.let { db.taskDao().upsert(it.copy(dirty = false)) }
            true
        } else {
            requestSync()
            false
        }
    } catch (e: Exception) {
        requestSync()
        false
    }

    suspend fun clearCompleted() {
        val all = db.taskDao().observeAll()
        // 仅取一次当前值（Flow first）
        val completed = all.firstOrNull().orEmpty().filter { !it.deleted && it.completed }
        completed.forEach { task ->
            db.taskDao().upsert(task.copy(deleted = true, dirty = true, updatedAt = DateUtils.nowIso()))
            ReminderScheduler.cancel(application, task.id)
        }
        if (completed.isNotEmpty()) requestSync()
    }

    /** 批量操作只写 Room dirty，再走现有 sync push；不直接调用批量 REST 端点。 */
    suspend fun batchTasks(
        ids: List<String>,
        action: String,
        listId: String? = null,
        tagIds: List<String> = emptyList(),
        priority: TaskPriority? = null,
    ) {
        if (ids.isEmpty()) return
        val now = DateUtils.nowIso()
        val updated = db.taskDao().getByIds(ids.distinct()).mapNotNull { task ->
            if (task.purged) return@mapNotNull null
            val next = when (action) {
                "COMPLETE" -> if (task.completed) null else task.copy(completed = true)
                "REOPEN" -> if (!task.completed) null else task.copy(completed = false)
                "DELETE" -> if (task.deleted) null else task.copy(deleted = true)
                "MOVE" -> if (task.listId == listId) null else task.copy(listId = listId)
                "ADD_TAG" -> task.copy(tagIds = (task.tagIds + tagIds).distinct())
                "REMOVE_TAG" -> task.copy(tagIds = task.tagIds - tagIds.toSet())
                "SET_PRIORITY" -> task.copy(
                    priority = (priority ?: TaskPriority.NONE).name,
                    important = priority == TaskPriority.HIGH,
                )
                else -> null
            } ?: return@mapNotNull null
            next.copy(dirty = true, updatedAt = now)
        }
        if (updated.isEmpty()) return
        db.taskDao().upsertAll(updated)
        updated.forEach { task ->
            if (task.deleted || task.completed || task.reminderAt == null) ReminderScheduler.cancel(application, task.id)
        }
        requestSync()
    }

    /** 手动排序：与相邻任务交换 sortOrder，两个版本都进入 dirty 队列。 */
    suspend fun moveTask(id: String, visibleIds: List<String>, up: Boolean) {
        val index = visibleIds.indexOf(id)
        val target = if (up) index - 1 else index + 1
        if (index < 0 || target !in visibleIds.indices) return
        val pair = db.taskDao().getByIds(listOf(id, visibleIds[target])).associateBy { it.id }
        val current = pair[id] ?: return
        val adjacent = pair[visibleIds[target]] ?: return
        val now = DateUtils.nowIso()
        val base = visibleIds.mapNotNull { pair[it] }.filter { it.sortOrder != null }
            .minOfOrNull { it.sortOrder!! } ?: 0.0
        val currentOrder = current.sortOrder ?: (base + index * 10)
        val adjacentOrder = adjacent.sortOrder ?: (base + target * 10)
        db.taskDao().upsertAll(
            listOf(
                current.copy(sortOrder = adjacentOrder, dirty = true, updatedAt = now),
                adjacent.copy(sortOrder = currentOrder, dirty = true, updatedAt = now),
            ),
        )
        requestSync()
    }

    /** 本地修改通用流程：读取 → 变换 → 落库（dirty + 水位）→ 触发推送；返回修改后的任务 */
    private suspend fun mutateTask(id: String, transform: (TaskEntity) -> TaskEntity): TaskEntity? {
        val task = db.taskDao().getById(id) ?: return null
        val updated = transform(task).let {
            it.copy(dirty = true, updatedAt = DateUtils.nowIso(), purged = false)
        }
        db.taskDao().upsert(updated)
        requestSync()
        return updated
    }

    private suspend fun scheduleReminderFor(task: TaskEntity) {
        ReminderScheduler.scheduleOrCancel(application, task.id, task.title, task.reminderAt)
    }

    /* ---------------- 清单 / 分组 ---------------- */

    suspend fun createList(name: String, folderId: String?, color: String?, icon: String?) {
        val list = ListEntity(
            id = UUID.randomUUID().toString(),
            name = name,
            folderId = folderId,
            color = color,
            icon = icon,
            dirty = true,
            createdAt = DateUtils.nowIso(),
            updatedAt = DateUtils.nowIso(),
        )
        db.listDao().upsert(list)
        requestSync()
    }

    suspend fun updateList(id: String, name: String, folderId: String?, color: String?, icon: String?) {
        val list = db.listDao().getById(id) ?: return
        db.listDao().upsert(
            list.copy(name = name, folderId = folderId, color = color, icon = icon, dirty = true, updatedAt = DateUtils.nowIso()),
        )
        requestSync()
    }

    suspend fun deleteList(id: String) {
        val list = db.listDao().getById(id) ?: return
        db.listDao().upsert(list.copy(deleted = true, dirty = true, updatedAt = DateUtils.nowIso()))
        requestSync()
    }

    suspend fun createFolder(name: String) {
        val existing = db.folderDao().observeAll().firstOrNull().orEmpty()
        val folder = FolderEntity(
            id = UUID.randomUUID().toString(),
            name = name,
            sortOrder = (existing.maxOfOrNull { it.sortOrder ?: 0 } ?: 0) + 10,
            dirty = true,
            createdAt = DateUtils.nowIso(),
            updatedAt = DateUtils.nowIso(),
        )
        db.folderDao().upsert(folder)
        requestSync()
    }

    suspend fun renameFolder(id: String, name: String) {
        val folder = db.folderDao().getById(id) ?: return
        db.folderDao().upsert(folder.copy(name = name, dirty = true, updatedAt = DateUtils.nowIso()))
        requestSync()
    }

    suspend fun deleteFolder(id: String) {
        val folder = db.folderDao().getById(id) ?: return
        db.folderDao().upsert(folder.copy(deleted = true, dirty = true, updatedAt = DateUtils.nowIso()))
        // 组内清单脱离分组（服务端同样处理，本地先行保证界面即时更新）
        val lists = db.listDao().observeAll().firstOrNull().orEmpty()
            .filter { !it.deleted && it.folderId == id }
        lists.forEach { list ->
            db.listDao().upsert(list.copy(folderId = null, dirty = true, updatedAt = DateUtils.nowIso()))
        }
        requestSync()
    }

    /* ---------------- 标签 ---------------- */

    suspend fun createTag(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val tag = TagEntity(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            dirty = true,
            createdAt = DateUtils.nowIso(),
            updatedAt = DateUtils.nowIso(),
        )
        db.tagDao().upsert(tag)
        requestSync()
    }

    suspend fun renameTag(id: String, name: String) {
        val tag = db.tagDao().getById(id) ?: return
        db.tagDao().upsert(tag.copy(name = name.trim(), dirty = true, updatedAt = DateUtils.nowIso()))
        requestSync()
    }

    /** 删除标签（软删除：任务上的引用保留，界面隐藏该标签） */
    suspend fun deleteTag(id: String) {
        val tag = db.tagDao().getById(id) ?: return
        db.tagDao().upsert(tag.copy(deleted = true, dirty = true, updatedAt = DateUtils.nowIso()))
        requestSync()
    }

    /** 设置任务的标签（全量替换） */
    suspend fun setTaskTags(taskId: String, tagIds: List<String>) {
        val task = db.taskDao().getById(taskId) ?: return
        db.taskDao().upsert(
            task.copy(tagIds = tagIds.distinct(), dirty = true, updatedAt = DateUtils.nowIso()),
        )
        requestSync()
    }

    /* ---------------- 步骤 ---------------- */

    suspend fun addStep(taskId: String, title: String) {
        val existing = db.stepDao().observeByTask(taskId).firstOrNull().orEmpty()
        val step = StepEntity(
            id = UUID.randomUUID().toString(),
            taskId = taskId,
            title = title,
            sortOrder = (existing.maxOfOrNull { it.sortOrder ?: 0 } ?: 0) + 10,
            dirty = true,
            createdAt = DateUtils.nowIso(),
            updatedAt = DateUtils.nowIso(),
        )
        db.stepDao().upsert(step)
        requestSync()
    }

    suspend fun setStepCompleted(stepId: String, completed: Boolean) =
        mutateStep(stepId) { it.copy(completed = completed) }

    suspend fun deleteStep(stepId: String) =
        mutateStep(stepId) { it.copy(deleted = true) }

    private suspend fun mutateStep(stepId: String, transform: (StepEntity) -> StepEntity): StepEntity? {
        val step = db.stepDao().getById(stepId) ?: return null
        val updated = transform(step).copy(dirty = true, updatedAt = DateUtils.nowIso())
        db.stepDao().upsert(updated)
        requestSync()
        return updated
    }

    /* ---------------- 附件 ---------------- */

    suspend fun uploadAttachment(taskId: String, uri: Uri): Result<AttachmentDto> = try {
        val resolver: ContentResolver = application.contentResolver
        var name = "附件"
        var size = 0L
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return Result.failure(Exception("无法读取所选文件"))
        if (size <= 0L) size = bytes.size.toLong()
        val part = MultipartBody.Part.createFormData(
            "file", name, bytes.toRequestBody("application/octet-stream".toMediaType()),
        )
        val dto = api.uploadAttachment(taskId, part)
        db.attachmentDao().upsert(
            AttachmentEntity(
                id = dto.id,
                taskId = dto.taskId ?: taskId,
                name = dto.name,
                size = dto.size,
                downloadUrl = dto.downloadUrl,
                createdAt = dto.createdAt,
                updatedAt = dto.updatedAt,
            ),
        )
        Result.success(dto)
    } catch (e: Exception) {
        Result.failure(Exception(errorMessage(e)))
    }

    /** 下载到 cache/attachments 并返回文件（由界面经 FileProvider 打开） */
    suspend fun downloadAttachment(attachmentId: String): Result<File> = try {
        val entity = db.attachmentDao().getById(attachmentId)
            ?: return Result.failure(Exception("附件不存在"))
        val dir = File(application.cacheDir, "attachments").apply { mkdirs() }
        val file = File(dir, entity.name.ifBlank { attachmentId })
        val body = api.downloadAttachment(attachmentId)
        file.outputStream().use { out -> body.byteStream().use { it.copyTo(out) } }
        Result.success(file)
    } catch (e: Exception) {
        Result.failure(Exception(errorMessage(e)))
    }

    /** 删除附件：REST 即时删除，本地同步移除；离线时仅本地移除（下次全量拉取会校正） */
    suspend fun deleteAttachment(attachmentId: String) {
        try {
            api.deleteAttachment(attachmentId)
        } catch (e: Exception) {
            // 离线容忍：本地先移除，pull 全量时会带回最新状态
        }
        db.attachmentDao().deleteById(attachmentId)
    }

    /* ---------------- 习惯 / 打卡 / 专注（本地优先） ---------------- */

    suspend fun createHabit(name: String, icon: String?, color: String?): HabitEntity {
        val now = DateUtils.nowIso()
        val habit = HabitEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            icon = icon,
            color = color,
            archived = false,
            deleted = false,
            dirty = true,
            createdAt = now,
            updatedAt = now,
        )
        db.habitDao().upsert(habit)
        requestSync()
        return habit
    }

    suspend fun updateHabit(id: String, name: String, icon: String?, color: String?, archived: Boolean) {
        val old = db.habitDao().getById(id) ?: return
        val now = DateUtils.nowIso()
        db.habitDao().upsert(old.copy(
            name = name.trim(), icon = icon, color = color, archived = archived,
            deleted = false, dirty = true, updatedAt = now,
        ))
        requestSync()
    }

    suspend fun setHabitCheckin(habitId: String, date: String, completed: Boolean): HabitCheckinEntity? {
        val habit = db.habitDao().getById(habitId) ?: return null
        if (habit.archived && completed) return null
        val now = DateUtils.nowIso()
        val id = HabitCheckinId.of(habitId, java.time.LocalDate.parse(date))
        val old = db.habitCheckinDao().getByHabitAndDate(habitId, date)
        val checkin = old?.copy(
            completed = completed,
            checkedAt = if (completed) now else null,
            deleted = false,
            dirty = true,
            updatedAt = now,
        ) ?: HabitCheckinEntity(
            id = id,
            habitId = habitId,
            checkinDate = date,
            completed = completed,
            checkedAt = if (completed) now else null,
            deleted = false,
            dirty = true,
            createdAt = now,
            updatedAt = now,
        )
        db.habitCheckinDao().upsert(checkin)
        requestSync()
        return checkin
    }

    suspend fun saveFocusSession(
        taskId: String?,
        focusDate: String,
        startedAt: String,
        endedAt: String,
        plannedDurationSeconds: Int,
        actualDurationSeconds: Int,
        status: String,
    ): FocusSessionEntity {
        val now = DateUtils.nowIso()
        val taskTitle = taskId?.let { db.taskDao().getById(it)?.title } ?: "自由专注"
        val session = FocusSessionEntity(
            id = UUID.randomUUID().toString(),
            taskId = taskId,
            taskTitle = taskTitle,
            focusDate = focusDate,
            startedAt = startedAt,
            endedAt = endedAt,
            plannedDurationSeconds = plannedDurationSeconds,
            actualDurationSeconds = actualDurationSeconds,
            status = status,
            deleted = false,
            dirty = true,
            createdAt = now,
            updatedAt = now,
        )
        db.focusSessionDao().upsert(session)
        requestSync()
        return session
    }

    /* ---------------- 多端同步 ---------------- */

    /**
     * 同步流程：pull → push → 再 pull → 保存最终水位线。
     * push 返回的开始时间用于第二次 pull，确保 push 期间生成的下一次 occurrence 不会丢失。
     */
    suspend fun sync(): SyncResult {
        val token = settings.token.firstOrNull()
        if (token.isNullOrBlank()) return SyncResult(ok = false, error = "未登录")
        return try {
            val pulled = pullChanges()
            val (pushStartTime, conflicts) = pushChanges()
            val postPush = pullChanges(SyncWaterlinePolicy.pullSinceAfterPush(pulled.serverTime, pushStartTime))
            var finalServerTime = SyncWaterlinePolicy.finalServerTime(pulled.serverTime, pushStartTime, postPush.serverTime)
            if (conflicts > 0) {
                // 冲突记录已按推送时版本条件清脏；全量重拉让服务端版本覆盖，新编辑仍保持 dirty。
                settings.setSyncSince("")
                val fullPull = pullChanges("")
                finalServerTime = fullPull.serverTime.ifBlank { finalServerTime }
            }
            if (finalServerTime.isNotBlank()) settings.setSyncSince(finalServerTime)
            ReminderScheduler.rescheduleAll(application)
            SyncResult(ok = true, conflicts = conflicts)
        } catch (e: Exception) {
            SyncResult(ok = false, error = errorMessage(e))
        }
    }

    /** 拉取并合并；sinceOverride=null 使用已保存水位线，空字符串表示全量。 */
    private suspend fun pullChanges(sinceOverride: String? = null): SyncChangesDto {
        val since = sinceOverride ?: settings.syncSince.firstOrNull().orEmpty()
        val changes = api.pullChanges(since.ifBlank { null })

        // LWW：本地有未推送修改且不旧于服务端 → 保留本地；否则以服务端为准
        val localFolders = db.folderDao().getByIds(changes.folders.map { it.id }).associateBy { it.id }
        val folderUpserts = changes.folders.mapNotNull { dto ->
            val local = localFolders[dto.id]
            if (local != null && local.dirty && (local.updatedAt ?: "") >= (dto.updatedAt ?: "")) {
                null
            } else {
                dto.toEntity()
            }
        }
        if (folderUpserts.isNotEmpty()) db.folderDao().upsertAll(folderUpserts)

        val localLists = db.listDao().getByIds(changes.lists.map { it.id }).associateBy { it.id }
        val listUpserts = changes.lists.mapNotNull { dto ->
            val local = localLists[dto.id]
            if (local != null && local.dirty && (local.updatedAt ?: "") >= (dto.updatedAt ?: "")) {
                null
            } else {
                dto.toEntity()
            }
        }
        if (listUpserts.isNotEmpty()) db.listDao().upsertAll(listUpserts)

        val localTags = db.tagDao().getByIds(changes.tags.map { it.id }).associateBy { it.id }
        val tagUpserts = changes.tags.mapNotNull { dto ->
            val local = localTags[dto.id]
            if (local != null && local.dirty && (local.updatedAt ?: "") >= (dto.updatedAt ?: "")) {
                null
            } else {
                dto.toEntity()
            }
        }
        if (tagUpserts.isNotEmpty()) db.tagDao().upsertAll(tagUpserts)

        val localTasks = db.taskDao().getByIds(changes.tasks.map { it.id }).associateBy { it.id }
        val taskUpserts = changes.tasks.mapNotNull { dto ->
            val local = localTasks[dto.id]
            if (local != null && local.dirty && (local.updatedAt ?: "") >= (dto.updatedAt ?: "")) {
                null
            } else {
                dto.toEntity()
            }
        }
        if (taskUpserts.isNotEmpty()) db.taskDao().upsertAll(taskUpserts)

        val localSteps = db.stepDao().getByIds(changes.steps.map { it.id }).associateBy { it.id }
        val stepUpserts = changes.steps.mapNotNull { dto ->
            val local = localSteps[dto.id]
            if (local != null && local.dirty && (local.updatedAt ?: "") >= (dto.updatedAt ?: "")) {
                null
            } else {
                dto.toEntity()
            }
        }
        if (stepUpserts.isNotEmpty()) db.stepDao().upsertAll(stepUpserts)

        if (changes.attachments.isNotEmpty()) db.attachmentDao().upsertAll(changes.attachments.map { it.toEntity() })

        val localHabits = db.habitDao().getByIds(changes.habits.map { it.id }).associateBy { it.id }
        val habitUpserts = changes.habits.mapNotNull { dto ->
            val local = localHabits[dto.id]
            if (local != null && local.dirty && (local.updatedAt ?: "") >= (dto.updatedAt ?: "")) null else dto.toEntity()
        }
        if (habitUpserts.isNotEmpty()) db.habitDao().upsertAll(habitUpserts)

        val localCheckins = db.habitCheckinDao().getByIds(changes.habitCheckins.map { it.id }).associateBy { it.id }
        val checkinUpserts = changes.habitCheckins.mapNotNull { dto ->
            val local = localCheckins[dto.id]
            if (local != null && local.dirty && (local.updatedAt ?: "") >= (dto.updatedAt ?: "")) null else dto.toEntity()
        }
        if (checkinUpserts.isNotEmpty()) db.habitCheckinDao().upsertAll(checkinUpserts)

        val localSessions = db.focusSessionDao().getByIds(changes.focusSessions.map { it.id }).associateBy { it.id }
        val sessionUpserts = changes.focusSessions.mapNotNull { dto ->
            val local = localSessions[dto.id]
            if (local != null && local.dirty && (local.updatedAt ?: "") >= (dto.updatedAt ?: "")) null else dto.toEntity()
        }
        if (sessionUpserts.isNotEmpty()) db.focusSessionDao().upsertAll(sessionUpserts)
        return changes
    }

    /** 推送 dirty 记录；返回 (serverTime, 冲突数) */
    private suspend fun pushChanges(): Pair<String, Int> {
        val folders = db.folderDao().dirtyFolders()
        val lists = db.listDao().dirtyLists()
        val tags = db.tagDao().dirtyTags()
        val tasks = db.taskDao().dirtyTasks()
        val steps = db.stepDao().dirtySteps()
        val habits = db.habitDao().dirtyHabits()
        val checkins = db.habitCheckinDao().dirtyCheckins()
        val sessions = db.focusSessionDao().dirtySessions()
        if (folders.isEmpty() && lists.isEmpty() && tags.isEmpty() && tasks.isEmpty() && steps.isEmpty()
            && habits.isEmpty() && checkins.isEmpty() && sessions.isEmpty()) {
            return "" to 0
        }
        val result = api.pushChanges(
            SyncPushDto(
                folders = folders.map { it.toDto() },
                lists = lists.map { it.toDto() },
                tags = tags.map { it.toDto() },
                tasks = tasks.map { it.toDto() },
                steps = steps.map { it.toDto() },
                habits = habits.map { it.toDto() },
                habitCheckins = checkins.map { it.toDto() },
                focusSessions = sessions.map { it.toDto() },
            ),
        )
        // 原子条件清脏：只清理仍等于推送时 updatedAt 的记录，请求期间的新编辑保留 dirty。
        folders.forEach { db.folderDao().markCleanIfUpdatedAt(it.id, it.updatedAt) }
        lists.forEach { db.listDao().markCleanIfUpdatedAt(it.id, it.updatedAt) }
        tags.forEach { db.tagDao().markCleanIfUpdatedAt(it.id, it.updatedAt) }
        tasks.forEach { db.taskDao().markCleanIfUpdatedAt(it.id, it.updatedAt) }
        steps.forEach { db.stepDao().markCleanIfUpdatedAt(it.id, it.updatedAt) }
        habits.forEach { db.habitDao().markCleanIfUpdatedAt(it.id, it.updatedAt) }
        checkins.forEach { db.habitCheckinDao().markCleanIfUpdatedAt(it.id, it.updatedAt) }
        sessions.forEach { db.focusSessionDao().markCleanIfUpdatedAt(it.id, it.updatedAt) }
        return result.serverTime to result.conflicts.size
    }

    private suspend fun requestSync() = SyncScheduler.requestNow(application)

    /* ---------------- 错误信息 ---------------- */

    /** 提取服务端错误 message，网络异常按原因给可行动的文案 */
    private fun errorMessage(e: Throwable): String = when (e) {
        is HttpException -> {
            // 405 多为 http:// 地址被 301 重定向后 POST 降级为 GET 所致
            if (e.code() == 405) {
                "服务器拒绝了该请求方法：请把服务器地址改为 https:// 开头（http 会被重定向）"
            } else {
                val body = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
                runCatching { jsonLenient.decodeFromString<ApiErrorDto>(body ?: "").message }
                    .getOrNull() ?: "请求失败（${e.code()}）"
            }
        }
        is java.net.UnknownHostException -> "无法解析服务器地址（检查地址拼写与本机网络）"
        is java.net.ConnectException -> "无法连接服务器（后端未启动，或地址/端口不对）"
        is java.net.SocketTimeoutException -> "连接超时（服务器无响应；可切换 Wi-Fi/蜂窝网络对比排查）"
        is javax.net.ssl.SSLException -> "HTTPS 连接失败（证书无效或端口不对）"
        is java.io.IOException -> "网络不可达"
        else -> e.message ?: "操作失败"
    }
}

/* ---------------- DTO ↔ Entity 映射 ---------------- */

internal fun TaskDto.toEntity(dirty: Boolean = false): TaskEntity {
    val repeat = RepeatRules.normalize(repeatType, repeatInterval, repeatWeekdays, repeatDayOfMonth, repeatUntil, repeatCount, repeatOccurrence)
    return TaskEntity(
        id = id,
        listId = listId,
        title = title,
        notes = notes,
        dueDate = dueDate,
        dueTime = dueTime,
        dueEndTime = dueEndTime,
        reminderAt = reminderAt,
        important = important,
        priority = priority,
        myDayDate = myDayDate,
        completed = completed,
        repeatType = repeat.type,
        repeatInterval = repeat.interval,
        repeatWeekdays = repeat.weekdays,
        repeatDayOfMonth = repeat.dayOfMonth,
        repeatUntil = repeat.until,
        repeatCount = repeat.count,
        repeatOccurrence = repeat.occurrence,
        sortOrder = sortOrder,
        tagIds = tagIds,
        deleted = deleted,
        purged = purged,
        dirty = dirty,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}

internal fun TaskEntity.toDto(): TaskDto {
    val repeat = RepeatRules.normalize(repeatType, repeatInterval, repeatWeekdays, repeatDayOfMonth, repeatUntil, repeatCount, repeatOccurrence)
    return TaskDto(
        id = id,
        listId = listId,
        title = title,
        notes = notes,
        dueDate = dueDate,
        dueTime = dueTime,
        dueEndTime = dueEndTime,
        reminderAt = reminderAt,
        important = isHighPriority,
        priority = effectivePriority.name,
        myDayDate = myDayDate,
        completed = completed,
        repeatType = repeat.type,
        repeatInterval = repeat.interval,
        repeatWeekdays = repeat.weekdays,
        repeatDayOfMonth = repeat.dayOfMonth,
        repeatUntil = repeat.until,
        repeatCount = repeat.count,
        repeatOccurrence = repeat.occurrence,
        sortOrder = sortOrder,
        tagIds = tagIds,
        deleted = deleted,
        purged = purged,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}

internal fun TagDto.toEntity(dirty: Boolean = false): TagEntity = TagEntity(
    id = id,
    name = name,
    deleted = deleted,
    dirty = dirty,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun TagEntity.toDto(): TagDto = TagDto(
    id = id,
    name = name,
    deleted = deleted,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun StepDto.toEntity(dirty: Boolean = false): StepEntity = StepEntity(
    id = id,
    taskId = taskId.orEmpty(),
    title = title,
    completed = completed,
    sortOrder = sortOrder,
    deleted = deleted,
    dirty = dirty,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun StepEntity.toDto(): StepDto = StepDto(
    id = id,
    taskId = taskId,
    title = title,
    completed = completed,
    sortOrder = sortOrder,
    deleted = deleted,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun ListDto.toEntity(dirty: Boolean = false): ListEntity = ListEntity(
    id = id,
    name = name,
    folderId = folderId,
    color = color,
    icon = icon,
    deleted = deleted,
    dirty = dirty,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun ListEntity.toDto(): ListDto = ListDto(
    id = id,
    name = name,
    folderId = folderId,
    color = color,
    icon = icon,
    deleted = deleted,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun FolderDto.toEntity(dirty: Boolean = false): FolderEntity = FolderEntity(
    id = id,
    name = name,
    sortOrder = sortOrder,
    deleted = deleted,
    dirty = dirty,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun FolderEntity.toDto(): FolderDto = FolderDto(
    id = id,
    name = name,
    sortOrder = sortOrder,
    deleted = deleted,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun AttachmentDto.toEntity(): AttachmentEntity = AttachmentEntity(
    id = id,
    taskId = taskId.orEmpty(),
    name = name,
    size = size,
    downloadUrl = downloadUrl,
    deleted = deleted,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun HabitDto.toEntity(dirty: Boolean = false): HabitEntity = HabitEntity(
    id = id,
    name = name,
    icon = icon,
    color = color,
    archived = archived,
    deleted = deleted,
    dirty = dirty,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun HabitEntity.toDto(): HabitDto = HabitDto(
    id = id,
    name = name,
    icon = icon,
    color = color,
    archived = archived,
    deleted = deleted,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun HabitCheckinDto.toEntity(dirty: Boolean = false): HabitCheckinEntity = HabitCheckinEntity(
    id = id,
    habitId = habitId,
    checkinDate = checkinDate,
    completed = completed,
    checkedAt = checkedAt,
    deleted = deleted,
    dirty = dirty,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun HabitCheckinEntity.toDto(): HabitCheckinDto = HabitCheckinDto(
    id = id,
    habitId = habitId,
    checkinDate = checkinDate,
    completed = completed,
    checkedAt = checkedAt,
    deleted = deleted,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun FocusSessionDto.toEntity(dirty: Boolean = false): FocusSessionEntity = FocusSessionEntity(
    id = id,
    taskId = taskId,
    taskTitle = taskTitle,
    focusDate = focusDate,
    startedAt = startedAt,
    endedAt = endedAt,
    plannedDurationSeconds = plannedDurationSeconds,
    actualDurationSeconds = actualDurationSeconds,
    status = status,
    deleted = deleted,
    dirty = dirty,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun FocusSessionEntity.toDto(): FocusSessionDto = FocusSessionDto(
    id = id,
    taskId = taskId,
    taskTitle = taskTitle,
    focusDate = focusDate,
    startedAt = startedAt,
    endedAt = endedAt,
    plannedDurationSeconds = plannedDurationSeconds,
    actualDurationSeconds = actualDurationSeconds,
    status = status,
    deleted = deleted,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
