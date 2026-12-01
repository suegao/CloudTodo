package com.cloudtodo.android.sync

/** 同步水位线纯策略：push 后必须用 push 开始时间再 pull，最终保存第二次 pull 的时间。 */
object SyncWaterlinePolicy {
    fun pullSinceAfterPush(initialServerTime: String, pushStartTime: String): String =
        pushStartTime.ifBlank { initialServerTime }

    fun finalServerTime(initialServerTime: String, pushStartTime: String, postPushServerTime: String): String =
        postPushServerTime.ifBlank { pushStartTime.ifBlank { initialServerTime } }
}

/** 仅清理仍等于推送时版本的 dirty，保留请求期间发生的新编辑。 */
object DirtyCleanPolicy {
    fun shouldClean(pushedUpdatedAt: String?, currentUpdatedAt: String?): Boolean =
        pushedUpdatedAt == currentUpdatedAt
}
