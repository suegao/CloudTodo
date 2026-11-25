package com.cloudtodo.android.data.repository

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.cloudtodo.android.data.local.db.AppDatabase
import com.cloudtodo.android.data.local.db.entity.AttachmentEntity
import com.cloudtodo.android.data.local.db.entity.FolderEntity
import com.cloudtodo.android.data.local.db.entity.ListEntity
import com.cloudtodo.android.data.local.db.entity.StepEntity
import com.cloudtodo.android.data.local.db.entity.TagEntity
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.data.prefs.SettingsStore
import com.cloudtodo.android.data.remote.ApiService
import com.cloudtodo.android.data.remote.dto.ApiErrorDto
import com.cloudtodo.android.data.remote.dto.AttachmentDto
import com.cloudtodo.android.data.remote.dto.AuthRequest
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
import com.cloudtodo.android.domain.model.TaskFilter
import com.cloudtodo.android.reminder.ReminderScheduler
import com.cloudtodo.android.sync.SyncScheduler
import com.cloudtodo.android.util.DateUtils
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
                !task.deleted && !task.completed &&
                    (task.myDayDate == null || task.myDayDate > today) &&
                    (task.important || (!task.dueDate.isNullOrBlank() && task.dueDate <= today))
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
                !task.deleted &&
                    ((!task.myDayDate.isNullOrBlank() && task.myDayDate <= today) ||
                        (!task.dueDate.isNullOrBlank() && task.dueDate <= today))
            }
        }

    /** 智能列表计数（我的一天 / 重要 / 已完成 / 回收站） */
    fun observeCounts(): Flow<SmartListCounts> =
        db.taskDao().observeAll().map { all ->
            val today = DateUtils.today()
            val live = all.filter { !it.deleted }
            SmartListCounts(
                myDay = live.count {
                    !it.completed && ((it.myDayDate != null && it.myDayDate <= today) ||
                        (!it.dueDate.isNullOrBlank() && it.dueDate <= today))
                },
                important = live.count { !it.completed && it.important },
                completed = live.count { it.completed },
                trash = all.count { it.deleted },
            )
        }

    /** 各标签的未完成任务数（侧边栏标签分区角标） */
    fun observeTagCounts(): Flow<Map<String, Int>> =
        db.taskDao().observeAll().map { all ->
            val live = all.filter { !it.deleted && !it.completed }
            val counts = HashMap<String, Int>()
            live.forEach { task ->
                task.tagIds.forEach { gid -> counts[gid] = (counts[gid] ?: 0) + 1 }
            }
            counts
        }

    fun observeTask(id: String): Flow<TaskEntity?> = db.taskDao().observeById(id)
    fun observeSteps(taskId: String): Flow<List<StepEntity>> = db.stepDao().observeByTask(taskId)
    fun observeAttachments(taskId: String): Flow<List<AttachmentEntity>> = db.attachmentDao().observeByTask(taskId)

    private fun matchesSpec(task: TaskEntity, spec: FilterSpec): Boolean {
        val today = DateUtils.today()
        return when (spec.filter) {
            TaskFilter.TRASH -> task.deleted
            TaskFilter.MY_DAY -> !task.deleted && !task.completed &&
                ((task.myDayDate != null && task.myDayDate <= today) ||
                    (!task.dueDate.isNullOrBlank() && task.dueDate <= today))
            TaskFilter.IMPORTANT -> !task.deleted && !task.completed && task.important
            TaskFilter.PLANNED -> !task.deleted && !task.completed && !task.dueDate.isNullOrBlank()
            TaskFilter.CALENDAR -> !task.deleted && !task.dueDate.isNullOrBlank()
            TaskFilter.ALL -> !task.deleted && !task.completed
            TaskFilter.COMPLETED -> !task.deleted && task.completed
            TaskFilter.LIST -> !task.deleted && !task.completed && task.listId == spec.listId
            TaskFilter.TAG -> !task.deleted && !task.completed && task.tagIds.contains(spec.tagId)
            TaskFilter.SEARCH -> !task.deleted && task.title.contains(spec.keyword, ignoreCase = true) &&
                (spec.includeCompleted || !task.completed)
        }
    }

    /* ---------------- 认证 ---------------- */

    suspend fun login(email: String, password: String): Result<Unit> = try {
        val resp = api.login(AuthRequest(email = email, password = password))
        require(resp.token.isNotBlank()) { "登录响应缺少令牌" }
        resetLocalData()
        settings.setToken(resp.token)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(Exception(errorMessage(e)))
    }

    suspend fun register(email: String, password: String, displayName: String): Result<Unit> = try {
        val resp = api.register(AuthRequest(email = email, password = password, displayName = displayName))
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

    suspend fun setServerBaseUrl(url: String) = settings.setBaseUrl(url)

    /** 存储模式（LOCAL / MINIO），网络不可达时返回 null */
    suspend fun storageType(): String? = try {
        api.storageInfo().storageType
    } catch (e: Exception) {
        null
    }

    /** 登出 / 换号：清空本地缓存与同步水位 */
    private suspend fun resetLocalData() {
        db.taskDao().deleteAll()
        db.listDao().deleteAll()
        db.folderDao().deleteAll()
        db.tagDao().deleteAll()
        db.stepDao().deleteAll()
        db.attachmentDao().deleteAll()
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
        val parsed = try {
            api.parseSmart(SmartParseRequest(text))
        } catch (e: Exception) {
            localParseSmart(text)
        }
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
        val task = TaskEntity(
            id = UUID.randomUUID().toString(),
            listId = listId,
            title = parsed.title.ifBlank { text },
            dueDate = parsed.dueDate ?: prefillDueDate,
            dueTime = parsed.dueTime ?: prefillDueTime.takeIf { parsed.dueDate == null || prefillDueDate != null },
            dueEndTime = prefillDueEndTime?.takeIf { parsed.dueTime == null && prefillDueDate != null },
            important = parsed.important,
            myDayDate = if (parsed.myDay) DateUtils.today() else myDay,
            repeatType = parsed.repeatType ?: "NONE",
            repeatInterval = parsed.repeatInterval,
            tagIds = tagIds,
            dirty = true,
            createdAt = DateUtils.nowIso(),
            updatedAt = DateUtils.nowIso(),
        )
        db.taskDao().upsert(task)
        requestSync()
    }

    suspend fun setTitle(id: String, title: String) =
        mutateTask(id) { it.copy(title = title) }

    suspend fun setNotes(id: String, notes: String?) =
        mutateTask(id) { it.copy(notes = notes) }

    suspend fun setDueDate(id: String, due: String?) =
        mutateTask(id) { it.copy(dueDate = due) }

    suspend fun setDueTime(id: String, time: String?) =
        mutateTask(id) { it.copy(dueTime = time) }

    suspend fun setDueEndTime(id: String, time: String?) =
        mutateTask(id) { it.copy(dueEndTime = time) }

    suspend fun setReminder(id: String, reminder: String?) {
        val task = mutateTask(id) { it.copy(reminderAt = reminder) } ?: return
        ReminderScheduler.scheduleOrCancel(application, task.id, task.title, task.reminderAt)
    }

    suspend fun setImportant(id: String, important: Boolean) =
        mutateTask(id) { it.copy(important = important) }

    suspend fun setMyDay(id: String, myDay: String?) =
        mutateTask(id) { it.copy(myDayDate = myDay) }

    suspend fun setList(id: String, listId: String?) =
        mutateTask(id) { it.copy(listId = listId) }

    suspend fun setRepeat(id: String, repeatType: String, interval: Int) =
        mutateTask(id) { it.copy(repeatType = repeatType, repeatInterval = interval) }

    /** 完成/重开：重复任务在线时走服务端 complete 端点（服务端生成下一次），离线回退本地标记 */
    suspend fun setCompleted(id: String, completed: Boolean) {
        val task = db.taskDao().getById(id) ?: return
        val isRepeat = task.repeatType != "NONE" && task.repeatType.isNotBlank()
        if (isRepeat) {
            val serverTask = try {
                if (completed) api.completeTask(id) else api.reopenTask(id)
            } catch (e: Exception) {
                null
            }
            if (serverTask != null) {
                db.taskDao().upsert(serverTask.toEntity(dirty = false))
                scheduleReminderFor(serverTask.toEntity(dirty = false))
                return
            }
        }
        mutateTask(id) { it.copy(completed = completed) }
    }

    suspend fun deleteTask(id: String) =
        mutateTask(id) { it.copy(deleted = true) }

    suspend fun restoreTask(id: String) =
        mutateTask(id) { it.copy(deleted = false) }

    /** 彻底清除：在线走服务端（附件物理文件删除），成功后本地物理移除；离线返回 false 保留回收站 */
    suspend fun deleteTaskPermanent(id: String): Boolean = try {
        val resp = api.purgeTask(id)
        if (resp.isSuccessful) {
            db.taskDao().deleteById(id)
            true
        } else {
            false
        }
    } catch (e: Exception) {
        false
    }

    suspend fun clearCompleted() {
        val all = db.taskDao().observeAll()
        // 仅取一次当前值（Flow first）
        val completed = all.firstOrNull().orEmpty().filter { !it.deleted && it.completed }
        completed.forEach { task ->
            db.taskDao().upsert(task.copy(deleted = true, dirty = true, updatedAt = DateUtils.nowIso()))
        }
        if (completed.isNotEmpty()) requestSync()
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

    /* ---------------- 多端同步 ---------------- */

    /**
     * 同步流程：拉取（LWW 合并）→ 推送（dirty 记录）→ 保存水位线。
     * 推送出现冲突时：冲突记录清脏标记并重置水位线，立即全量拉取以服务端版本覆盖本地。
     */
    suspend fun sync(): SyncResult {
        val token = settings.token.firstOrNull()
        if (token.isNullOrBlank()) return SyncResult(ok = false, error = "未登录")
        return try {
            val pulled = pullChanges()
            val (pushedServerTime, conflicts) = pushChanges()
            val serverTime = pushedServerTime.ifBlank { pulled.serverTime }
            if (serverTime.isNotBlank()) settings.setSyncSince(serverTime)
            if (conflicts > 0) {
                // 服务端版本较新：清脏标记 + 全量重拉，让本地被服务端版本覆盖
                settings.setSyncSince("")
                pullChanges()
            }
            ReminderScheduler.rescheduleAll(application)
            SyncResult(ok = true, conflicts = conflicts)
        } catch (e: Exception) {
            SyncResult(ok = false, error = errorMessage(e))
        }
    }

    /** 拉取并合并（since 为空 = 全量）；返回响应（serverTime 供调用方保存水位线） */
    private suspend fun pullChanges(): SyncChangesDto {
        val since = settings.syncSince.firstOrNull().orEmpty()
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
        return changes
    }

    /** 推送 dirty 记录；返回 (serverTime, 冲突数) */
    private suspend fun pushChanges(): Pair<String, Int> {
        val folders = db.folderDao().dirtyFolders()
        val lists = db.listDao().dirtyLists()
        val tags = db.tagDao().dirtyTags()
        val tasks = db.taskDao().dirtyTasks()
        val steps = db.stepDao().dirtySteps()
        if (folders.isEmpty() && lists.isEmpty() && tags.isEmpty() && tasks.isEmpty() && steps.isEmpty()) {
            return "" to 0
        }
        val result = api.pushChanges(
            SyncPushDto(
                folders = folders.map { it.toDto() },
                lists = lists.map { it.toDto() },
                tags = tags.map { it.toDto() },
                tasks = tasks.map { it.toDto() },
                steps = steps.map { it.toDto() },
            ),
        )
        val conflictIds = result.conflicts.map { it.id }.toSet()
        val accepted = { ids: List<String> -> ids.filterNot { it in conflictIds } }
        if (folders.isNotEmpty()) db.folderDao().markClean(accepted(folders.map { it.id }))
        if (lists.isNotEmpty()) db.listDao().markClean(accepted(lists.map { it.id }))
        if (tags.isNotEmpty()) db.tagDao().markClean(accepted(tags.map { it.id }))
        if (tasks.isNotEmpty()) db.taskDao().markClean(accepted(tasks.map { it.id }))
        if (steps.isNotEmpty()) db.stepDao().markClean(accepted(steps.map { it.id }))
        return result.serverTime to result.conflicts.size
    }

    private suspend fun requestSync() = SyncScheduler.requestNow(application)

    /* ---------------- 智能语法本地回退解析 ---------------- */

    /** 服务端不可达时的简易解析（语义对齐 SmartParseUtil 的常用子集） */
    private fun localParseSmart(text: String): SmartParseDto {
        var title = text
        var listName: String? = null
        var important = false
        var myDay = false
        var repeatType: String? = null
        var dueDate: String? = null
        var dueTime: String? = null
        val today = DateUtils.today()

        // 标签：#标签名（可多个）
        val tagNames = mutableListOf<String>()
        Regex("#([^#\\s]+)").findAll(title).forEach { m ->
            val name = m.groupValues[1]
            if (name.isNotEmpty() && name !in tagNames) tagNames.add(name)
            title = title.replace(m.value, " ")
        }
        // 清单：@清单名
        Regex("@([^@\\s]+)").find(title)?.let { m ->
            listName = m.groupValues[1]
            title = title.replace(m.value, "")
        }
        if (Regex("[!！]").containsMatchIn(title)) {
            important = true
            title = title.replace(Regex("[!！]"), "")
        }
        if (title.contains("我的一天")) {
            myDay = true
            title = title.replace("我的一天", "")
        }
        listOf(
            "每周" to "WEEKLY", "每月" to "MONTHLY", "每年" to "YEARLY",
        ).forEach { (kw, type) ->
            if (repeatType == null && title.contains(kw)) {
                repeatType = type
                title = title.replace(kw, "")
            }
        }
        when {
            title.contains("今天") -> { dueDate = today; title = title.replace("今天", "") }
            title.contains("明天") -> { dueDate = DateUtils.plusDays(today, 1); title = title.replace("明天", "") }
            title.contains("后天") -> { dueDate = DateUtils.plusDays(today, 2); title = title.replace("后天", "") }
            title.contains("大后天") -> { dueDate = DateUtils.plusDays(today, 3); title = title.replace("大后天", "") }
            else -> {
                Regex("(?:周|星期)([一二三四五六日天])").find(title)?.let { m ->
                    val map = mapOf('一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '日' to 0, '天' to 0)
                    val target = map[m.groupValues[1][0]] ?: 1
                    val (y, mo, d) = listOf(
                        today.substring(0, 4).toInt(),
                        today.substring(5, 7).toInt(),
                        today.substring(8, 10).toInt(),
                    )
                    val dow = java.time.LocalDate.of(y, mo, d).dayOfWeek.value // 周一=1
                    var diff = (target - dow + 7) % 7
                    if (diff == 0) diff = 7
                    dueDate = DateUtils.plusDays(today, diff)
                    title = title.replace(m.value, "")
                }
            }
        }
        Regex("(\\d{1,2})\\s*[点:：]\\s*(半|\\d{1,2})?").find(title)?.let { m ->
            val h = m.groupValues[1].toInt().coerceAtMost(23)
            val mm = if (m.groupValues[2] == "半") 30 else (m.groupValues[2].toIntOrNull() ?: 0).coerceAtMost(59)
            dueTime = String.format("%02d:%02d", h, mm)
            title = title.replace(m.value, "")
        }
        return SmartParseDto(
            title = title.replace(Regex("\\s{2,}"), " ").trim(),
            dueDate = dueDate,
            dueTime = dueTime,
            important = important,
            repeatType = repeatType,
            repeatInterval = 1,
            listName = listName,
            tagNames = tagNames,
            myDay = myDay,
        )
    }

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

internal fun TaskDto.toEntity(dirty: Boolean = false): TaskEntity = TaskEntity(
    id = id,
    listId = listId,
    title = title,
    notes = notes,
    dueDate = dueDate,
    dueTime = dueTime,
    dueEndTime = dueEndTime,
    reminderAt = reminderAt,
    important = important,
    myDayDate = myDayDate,
    completed = completed,
    repeatType = repeatType ?: "NONE",
    repeatInterval = repeatInterval,
    sortOrder = sortOrder,
    tagIds = tagIds,
    deleted = deleted,
    dirty = dirty,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun TaskEntity.toDto(): TaskDto = TaskDto(
    id = id,
    listId = listId,
    title = title,
    notes = notes,
    dueDate = dueDate,
    dueTime = dueTime,
    dueEndTime = dueEndTime,
    reminderAt = reminderAt,
    important = important,
    myDayDate = myDayDate,
    completed = completed,
    repeatType = repeatType,
    repeatInterval = repeatInterval,
    sortOrder = sortOrder,
    tagIds = tagIds,
    deleted = deleted,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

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
