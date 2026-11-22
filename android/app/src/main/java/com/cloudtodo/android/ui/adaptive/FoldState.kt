package com.cloudtodo.android.ui.adaptive

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalDensity
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo

/**
 * 折叠屏铰链朝向。
 */
enum class FoldAxis {
    /** 非折叠设备 / 无有效折痕 */
    None,

    /** 竖向折痕（展开书本态）：左右分栏 */
    Vertical,

    /** 横向折痕（半开桌面态）：上下分栏 */
    Horizontal,
}

/**
 * 折叠铰链信息（纯数据类，不依赖 Android 类型，便于 JVM 单元测试）。
 *
 * @param separating 铰链是否**分隔**显示区域。为 true 时内容不能跨过折痕，
 *   两个 pane 必须分别落在折痕两侧。
 * @param axis 铰链朝向。
 * @param positionDp 铰链中心沿折痕轴向的位置（dp，**窗口坐标系**，原点在窗口左上角）。
 * @param thicknessDp 铰链宽度（dp，沿折痕轴向的厚度）。
 */
data class FoldState(
    val separating: Boolean,
    val axis: FoldAxis,
    val positionDp: Float,
    val thicknessDp: Float,
) {
    /** 铰链前缘（dp，窗口坐标系） */
    val startDp: Float get() = positionDp - thicknessDp / 2f

    /** 铰链后缘（dp，窗口坐标系） */
    val endDp: Float get() = positionDp + thicknessDp / 2f
}

/**
 * 监听窗口的折叠特征（androidx.window）。
 *
 * 非折叠设备 / 权限不足 / 窗口库不可用时返回 null，调用方退化为「按宽度分栏」。
 */
@Composable
fun rememberFoldState(activity: Activity?): FoldState? {
    val density = LocalDensity.current
    return produceState<FoldState?>(initialValue = null, activity) {
        if (activity == null) return@produceState
        val tracker = WindowInfoTracker.getOrCreate(activity)
        tracker.windowLayoutInfo(activity).collect { layoutInfo ->
            value = layoutInfo.toFoldState(density.density)
        }
    }.value
}

/** 把 [WindowLayoutInfo] 里的折叠特征转换成 [FoldState]（取第一个折痕）。 */
private fun WindowLayoutInfo.toFoldState(density: Float): FoldState? {
    val fold = displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull() ?: return null
    val axis = when (fold.orientation) {
        FoldingFeature.Orientation.VERTICAL -> FoldAxis.Vertical
        FoldingFeature.Orientation.HORIZONTAL -> FoldAxis.Horizontal
        else -> FoldAxis.None
    }
    val bounds = fold.bounds
    val widthPx = bounds.width()
    val heightPx = bounds.height()
    return FoldState(
        separating = fold.isSeparating,
        axis = axis,
        positionDp = when (axis) {
            FoldAxis.Vertical -> (bounds.left + widthPx / 2f) / density
            FoldAxis.Horizontal -> (bounds.top + heightPx / 2f) / density
            FoldAxis.None -> 0f
        },
        thicknessDp = when (axis) {
            FoldAxis.Vertical -> widthPx / density
            FoldAxis.Horizontal -> heightPx / density
            FoldAxis.None -> 0f
        },
    )
}
