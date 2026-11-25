package com.cloudtodo.android.data.local.db

import androidx.room.TypeConverter

/**
 * Room 类型转换器：把任务的标签 id 列表存成单个字符串列。
 *
 * 标签 id 是 UUID（不含分隔符），用逗号连接即可安全还原；
 * 空列表存空串，还原为空列表。
 */
class Converters {

    @TypeConverter
    fun fromStringList(value: List<String>?): String = value?.filter { it.isNotBlank() }?.joinToString(",") ?: ""

    @TypeConverter
    fun toStringList(value: String?): List<String> =
        value?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
}
