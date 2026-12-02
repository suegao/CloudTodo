package com.cloudtodo.android.ui

/** 应用主分区；专注与习惯不复用任务 FilterSpec。 */
enum class AppSection(val label: String, val icon: String) {
    TASKS("任务", "📋"),
    FOCUS("专注", "⏱"),
    HABITS("习惯", "✅"),
}
