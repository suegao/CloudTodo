package com.cloudtodo.android.data.remote

import java.net.URI
import java.net.URISyntaxException

/** 服务器地址校验与规范化；同地址比较不区分末尾斜杠。 */
object ServerUrls {
    fun normalize(raw: String): String {
        val value = raw.trim().ifBlank { com.cloudtodo.android.data.prefs.SettingsStore.DEFAULT_BASE_URL }
        val uri = try {
            URI(value)
        } catch (e: URISyntaxException) {
            throw IllegalArgumentException("服务器地址格式不正确")
        }
        require(uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) {
            "服务器地址必须以 http:// 或 https:// 开头"
        }
        require(!uri.host.isNullOrBlank()) { "服务器地址缺少主机名" }
        require(uri.userInfo == null) { "服务器地址不能包含账号信息" }
        require(uri.query == null && uri.fragment == null) { "服务器地址不能包含查询参数或片段" }
        val path = uri.path.orEmpty().ifEmpty { "/" }
        val normalizedPath = if (path.endsWith("/")) path else "$path/"
        return URI(uri.scheme.lowercase(), uri.authority, normalizedPath, null, null).toASCIIString()
    }
}

object ServerSwitchPolicy {
    fun shouldResetData(currentNormalized: String, nextNormalized: String): Boolean =
        currentNormalized.trim().removeSuffix("/") != nextNormalized.trim().removeSuffix("/")
}
