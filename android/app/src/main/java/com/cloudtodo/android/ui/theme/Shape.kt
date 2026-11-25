package com.cloudtodo.android.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * 圆角令牌（对齐 Web 端 --radius-* 与原型 android.css 的 --r-*）：
 * extraLarge 28（对话框）/ large 16（FAB、输入栏）/ medium 12（任务卡、建议卡）/
 * small 8（小浮层）。
 */
val CloudTodoShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
