package com.cloudtodo.android.data.remote.dto

import kotlinx.serialization.Serializable

/* ============================================================
 * 网络传输对象：与 docs/API.md 及后端 DTO 对齐。
 * 全字段带默认值，配合 Json { ignoreUnknownKeys, coerceInputValues }
 * 对服务端响应做宽松解析（审计字段 createdBy/updatedBy 等不出现）。
 * ============================================================ */

/* ---------------- 认证 ---------------- */

@Serializable
data class AuthRequest(
    val email: String,
    val password: String,
    val displayName: String? = null,
)

/** GET /api/auth/crypto-key：服务端下发的 RSA-OAEP-256 公钥。 */
@Serializable
data class CryptoKeyDto(
    val keyId: String,
    val algorithm: String,
    val publicKey: String,
    val publicKeyFingerprint: String,
    val issuedAt: String,
    val expiresAt: String,
)

/** 登录/注册加密信封；AAD 严格按 keyId、requestId、timestamp、path 顺序构造。 */
@Serializable
data class EncryptedAuthRequest(
    val version: Int = 1,
    val keyId: String,
    val algorithm: String = "AES-256-GCM+RSA-OAEP-256",
    val requestId: String,
    val timestamp: String,
    val path: String,
    val iv: String,
    val encryptedKey: String,
    val ciphertext: String,
    val authTag: String,
)

@Serializable
data class UserDto(
    val id: String = "",
    val email: String = "",
    val displayName: String? = null,
)

@Serializable
data class AuthResponse(
    val token: String = "",
    val expiresAt: String? = null,
    val user: UserDto? = null,
)

/* ---------------- 系统 ---------------- */

@Serializable
data class StorageInfoDto(
    val storageType: String? = null,
)

/* ---------------- 清单 / 分组 ---------------- */

@Serializable
data class ListDto(
    val id: String = "",
    val name: String = "",
    val folderId: String? = null,
    val color: String? = null,
    val icon: String? = null,
    val deleted: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class TagDto(
    val id: String = "",
    val name: String = "",
    val deleted: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class FolderDto(
    val id: String = "",
    val name: String = "",
    val sortOrder: Int? = null,
    val deleted: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

/* ---------------- 任务 / 步骤 / 附件 ---------------- */

@Serializable
data class StepDto(
    val id: String = "",
    val taskId: String? = null,
    val title: String = "",
    val completed: Boolean = false,
    val sortOrder: Int? = null,
    val deleted: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class TaskDto(
    val id: String = "",
    val listId: String? = null,
    val title: String = "",
    val notes: String? = null,
    val dueDate: String? = null,
    /** 任务开始时间 HH:mm（空 = 全天） */
    val dueTime: String? = null,
    /** 任务结束时间 HH:mm */
    val dueEndTime: String? = null,
    val reminderAt: String? = null,
    val important: Boolean = false,
    val priority: String = "NONE",
    val myDayDate: String? = null,
    val completed: Boolean = false,
    val repeatType: String? = "NONE",
    val repeatInterval: Int = 1,
    val repeatWeekdays: String? = null,
    val repeatDayOfMonth: Int? = null,
    val repeatUntil: String? = null,
    val repeatCount: Int? = null,
    val repeatOccurrence: Int? = null,
    val sortOrder: Double? = null,
    /** 任务关联的标签 id 列表（跨清单的用户级标签，一个任务可挂多个） */
    val tagIds: List<String> = emptyList(),
    val deleted: Boolean = false,
    val purged: Boolean = false,
    val attachmentCount: Int = 0,
    /** 详情/创建响应内联步骤；同步协议不含此字段 */
    val steps: List<StepDto> = emptyList(),
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class AttachmentDto(
    val id: String = "",
    val taskId: String? = null,
    val name: String = "",
    val size: Long = 0,
    val downloadUrl: String? = null,
    val deleted: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class SmartParseRequest(
    val text: String,
)

/** POST /api/tasks/parse-smart 解析结果 */
@Serializable
data class SmartParseDto(
    val title: String = "",
    val dueDate: String? = null,
    val dueTime: String? = null,
    /** 服务端兼容字段；Web 约定时间只落 dueTime，不再自动设提醒，客户端忽略 */
    val reminderAt: String? = null,
    val important: Boolean = false,
    val repeatType: String? = null,
    val repeatInterval: Int = 1,
    val repeatWeekdays: String? = null,
    val repeatDayOfMonth: Int? = null,
    val repeatUntil: String? = null,
    val repeatCount: Int? = null,
    val repeatOccurrence: Int? = null,
    val priority: String? = null,
    val listName: String? = null,
    /** "#标签名" 命中的标签名称列表（可多个） */
    val tagNames: List<String> = emptyList(),
    val myDay: Boolean = false,
    /** 新服务端返回；旧返回为空时由本地解析器补齐预览 tokens */
    val tokens: List<SmartTokenDto> = emptyList(),
)

@Serializable
data class SmartTokenDto(
    val type: String = "",
    val raw: String = "",
    val start: Int = -1,
    val end: Int = -1,
    val value: kotlinx.serialization.json.JsonElement? = null,
    val label: String? = null,
)

/* ---------------- 批量操作 ---------------- */

@Serializable
data class BatchTaskRequest(
    val ids: List<String>,
    val action: String,
    val listId: String? = null,
    val tagIds: List<String>? = null,
    val priority: String? = null,
)

/* ---------------- 习惯 / 打卡 / 专注 ---------------- */

@Serializable
data class HabitDto(
    val id: String = "",
    val name: String = "",
    val icon: String? = null,
    val color: String? = null,
    val archived: Boolean = false,
    val deleted: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class HabitCheckinDto(
    val id: String = "",
    val habitId: String = "",
    val checkinDate: String = "",
    val completed: Boolean = false,
    val checkedAt: String? = null,
    val deleted: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class FocusSessionDto(
    val id: String = "",
    val taskId: String? = null,
    val taskTitle: String = "自由专注",
    val focusDate: String = "",
    val startedAt: String = "",
    val endedAt: String = "",
    val plannedDurationSeconds: Int = 0,
    val actualDurationSeconds: Int = 0,
    val status: String = "COMPLETED",
    val deleted: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class HabitRequest(
    val id: String? = null,
    val name: String,
    val icon: String? = null,
    val color: String? = null,
)

@Serializable
data class HabitUpdateRequest(
    val name: String,
    val icon: String? = null,
    val color: String? = null,
    val archived: Boolean = false,
)

@Serializable
data class HabitCheckinRequest(
    val id: String? = null,
    val completed: Boolean,
)

@Serializable
data class FocusSessionRequest(
    val id: String,
    val taskId: String? = null,
    val focusDate: String,
    val startedAt: String,
    val endedAt: String,
    val plannedDurationSeconds: Int,
    val actualDurationSeconds: Int,
    val status: String,
)

/* ---------------- 多端同步 ---------------- */

/** GET /api/sync/changes 响应（含软删除实体） */
@Serializable
data class SyncChangesDto(
    val serverTime: String = "",
    val folders: List<FolderDto> = emptyList(),
    val lists: List<ListDto> = emptyList(),
    val tags: List<TagDto> = emptyList(),
    val tasks: List<TaskDto> = emptyList(),
    val steps: List<StepDto> = emptyList(),
    val attachments: List<AttachmentDto> = emptyList(),
    val habits: List<HabitDto> = emptyList(),
    val habitCheckins: List<HabitCheckinDto> = emptyList(),
    val focusSessions: List<FocusSessionDto> = emptyList(),
)

/** POST /api/sync/push 请求（客户端生成 UUID，按 id upsert；folders 先于 lists 处理） */
@Serializable
data class SyncPushDto(
    val folders: List<FolderDto> = emptyList(),
    val lists: List<ListDto> = emptyList(),
    val tags: List<TagDto> = emptyList(),
    val tasks: List<TaskDto> = emptyList(),
    val steps: List<StepDto> = emptyList(),
    val habits: List<HabitDto> = emptyList(),
    val habitCheckins: List<HabitCheckinDto> = emptyList(),
    val focusSessions: List<FocusSessionDto> = emptyList(),
)

/** LWW 冲突条目：updatedAt 早于服务端版本的记录被拒收 */
@Serializable
data class SyncConflictDto(
    val type: String = "",
    val id: String = "",
    val reason: String? = null,
)

@Serializable
data class SyncPushResultDto(
    val serverTime: String = "",
    val conflicts: List<SyncConflictDto> = emptyList(),
)

/** 服务端错误体 {timestamp, status, error, message, path} */
@Serializable
data class ApiErrorDto(
    val message: String? = null,
)
