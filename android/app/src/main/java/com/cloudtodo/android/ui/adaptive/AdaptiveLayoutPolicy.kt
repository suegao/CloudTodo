package com.cloudtodo.android.ui.adaptive

import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import kotlin.math.floor

/**
 * 宽屏下的整体形态。
 */
enum class PaneMode {
    /** 单栏：列表整屏，详情整屏切换（手机竖屏 / 折叠态） */
    Single,

    /** 双栏：列表 | 详情并排（折叠屏展开 / 平板） */
    ListDetail,
}

/**
 * 导航形态。
 */
enum class NavStyle {
    /** 模态抽屉（覆盖在内容之上） */
    Drawer,

    /** 常驻导航栏（NavigationRail，横向占位） */
    Rail,
}

/**
 * 列表与详情两个 pane 的分隔方式。
 */
enum class SplitAxis {
    /** 不按折痕分隔，按权重左右分栏 */
    None,

    /** 竖向折痕：左右分栏，边界对齐折痕 */
    Vertical,

    /** 横向折痕：上下分栏，边界对齐折痕（半开桌面模式） */
    Horizontal,
}

/**
 * 自适应布局决策结果。
 *
 * @param paneMode 单栏 / 双栏。
 * @param navStyle 抽屉 / 常驻导航栏。
 * @param splitAxis 分栏方向（是否按折痕对齐）。
 * @param listWeight 列表 pane 权重（详情 pane 权重为 [AdaptiveLayoutPolicy.DETAIL_WEIGHT]）。
 */
data class AdaptiveLayout(
    val paneMode: PaneMode,
    val navStyle: NavStyle,
    val splitAxis: SplitAxis,
    val listWeight: Float,
    /** 标准列表详情：列表始终单列，不使用宽屏多列网格。 */
    val listColumns: Int = 1,
    /** 未选中任务时右栏只显示今日概览/建议/添加入口。 */
    val emptyDetailShowsOverview: Boolean = true,
)

/**
 * 自适应布局决策策略：**纯函数，不依赖 Android / Compose 运行时**，可 JVM 单元测试。
 *
 * 断点（Material 3 窗口尺寸类）：
 * - Compact（< 600dp）：单栏 + 模态抽屉 —— 手机竖屏、折叠态
 * - Medium（600–840dp）：双栏 + 模态抽屉 —— 小平板 / 分屏
 * - Expanded（≥ 840dp）：双栏 + 常驻导航栏 —— 折叠屏展开（Pixel Fold ≈841dp、Z Fold ≈904dp）、平板横屏
 */
object AdaptiveLayoutPolicy {

    /** 列表 pane 权重 */
    const val LIST_WEIGHT = 1f

    /** 详情 pane 权重 */
    const val DETAIL_WEIGHT = 1.2f

    /** 列表网格的最小列宽（dp） */
    const val MIN_LIST_COLUMN_DP = 340f

    /** 常驻导航栏宽度（dp） */
    const val RAIL_WIDTH_DP = 88f

    /** 单个 pane 的最小宽度（dp），低于此值视为空间不足 */
    const val MIN_PANE_DP = 240f

    /**
     * 根据窗口宽度类与折叠特征决定布局。
     */
    fun resolve(width: WindowWidthSizeClass, fold: FoldState?): AdaptiveLayout {
        val paneMode = if (width == WindowWidthSizeClass.Compact) PaneMode.Single else PaneMode.ListDetail
        val navStyle = if (width == WindowWidthSizeClass.Expanded) NavStyle.Rail else NavStyle.Drawer
        val splitAxis = when {
            fold == null || !fold.separating -> SplitAxis.None
            fold.axis == FoldAxis.Vertical -> SplitAxis.Vertical
            fold.axis == FoldAxis.Horizontal -> SplitAxis.Horizontal
            else -> SplitAxis.None
        }
        return AdaptiveLayout(
            paneMode = paneMode,
            navStyle = navStyle,
            splitAxis = splitAxis,
            listWeight = LIST_WEIGHT,
            listColumns = 1,
            emptyDetailShowsOverview = paneMode == PaneMode.ListDetail,
        )
    }

    /**
     * 列表区按可用宽度换算网格列数。
     *
     * @param listWidthDp 列表 pane 的可用宽度（dp）
     * @param minColumnDp 单列最小宽度（dp）
     */
    fun columnsFor(listWidthDp: Float, minColumnDp: Float = MIN_LIST_COLUMN_DP): Int {
        if (listWidthDp <= 0f || minColumnDp <= 0f) return 1
        return maxOf(1, floor(listWidthDp / minColumnDp).toInt())
    }

    /**
     * 无折痕时，列表 pane 在（扣除导航栏后的）可用宽度中的占比。
     */
    fun listWidthDp(availableWidthDp: Float, listWeight: Float = LIST_WEIGHT): Float =
        availableWidthDp * listWeight / (listWeight + DETAIL_WEIGHT)

    /**
     * 竖向折痕：列表 pane 右边界（相对可用区左边缘，dp）。
     * 折痕本身留白，两侧内容不跨过折痕。
     */
    fun listEndForVerticalFold(
        fold: FoldState,
        railWidthDp: Float,
        availableWidthDp: Float,
    ): Float {
        val hingeStart = fold.startDp - railWidthDp
        return hingeStart.coerceIn(MIN_PANE_DP, maxOf(MIN_PANE_DP, availableWidthDp - MIN_PANE_DP))
    }

    /**
     * 横向折痕：上方面板（列表）高度（dp）。
     * 折痕本身留白，上下两个面板不跨过折痕。
     */
    fun listHeightForHorizontalFold(
        fold: FoldState,
        availableHeightDp: Float,
    ): Float {
        val hingeTop = fold.startDp
        return hingeTop.coerceIn(MIN_PANE_DP, maxOf(MIN_PANE_DP, availableHeightDp - MIN_PANE_DP))
    }
}
