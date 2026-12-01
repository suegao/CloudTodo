package com.cloudtodo.android.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 中文字号层级（对齐 Web 端 styles.css 字号档位）。
 *
 * 与 Material3 默认 Typography 的差异：标题/正文字号略收紧一档，
 * 中文界面下减少视觉噪音；行高统一 1.4–1.5 保证多行可读性。
 */
val CloudTodoTypography = Typography(    // 大数字 / 空状态主视觉
    displaySmall = TextStyle(
        fontSize = 30.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Normal,
    ),
    // 页面大标题（登录页标题）
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
    ),
    // 顶栏标题
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Medium,
    ),
    // 卡片标题 / 分区标题
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Medium,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    // 正文（任务标题等）
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    // 辅助说明 / 同步时间
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
    ),
    // 行内小标签（任务 chips）
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Normal,
    ),
)

/** 基础字号缩放，设置页即时生效。 */
fun scaledTypography(scale: Float): Typography {
    val s = scale.coerceIn(0.85f, 1.3f)
    fun TextStyle.scaled() = copy(fontSize = fontSize * s, lineHeight = lineHeight * s)
    return CloudTodoTypography.copy(
        displayLarge = CloudTodoTypography.displayLarge.scaled(),
        displayMedium = CloudTodoTypography.displayMedium.scaled(),
        displaySmall = CloudTodoTypography.displaySmall.scaled(),
        headlineLarge = CloudTodoTypography.headlineLarge.scaled(),
        headlineMedium = CloudTodoTypography.headlineMedium.scaled(),
        headlineSmall = CloudTodoTypography.headlineSmall.scaled(),
        titleLarge = CloudTodoTypography.titleLarge.scaled(),
        titleMedium = CloudTodoTypography.titleMedium.scaled(),
        titleSmall = CloudTodoTypography.titleSmall.scaled(),
        bodyLarge = CloudTodoTypography.bodyLarge.scaled(),
        bodyMedium = CloudTodoTypography.bodyMedium.scaled(),
        bodySmall = CloudTodoTypography.bodySmall.scaled(),
        labelLarge = CloudTodoTypography.labelLarge.scaled(),
        labelMedium = CloudTodoTypography.labelMedium.scaled(),
        labelSmall = CloudTodoTypography.labelSmall.scaled(),
    )
}
