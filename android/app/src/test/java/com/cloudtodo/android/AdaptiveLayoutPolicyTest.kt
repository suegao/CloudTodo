package com.cloudtodo.android

import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import com.cloudtodo.android.ui.adaptive.AdaptiveLayoutPolicy
import com.cloudtodo.android.ui.adaptive.FoldAxis
import com.cloudtodo.android.ui.adaptive.FoldState
import com.cloudtodo.android.ui.adaptive.NavStyle
import com.cloudtodo.android.ui.adaptive.PaneMode
import com.cloudtodo.android.ui.adaptive.SplitAxis
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 自适应布局决策策略的纯 JVM 单元测试（不依赖设备 / 模拟器）。
 */
class AdaptiveLayoutPolicyTest {

    private fun verticalFold(centerDp: Float = 420f, thicknessDp: Float = 20f) = FoldState(
        separating = true,
        axis = FoldAxis.Vertical,
        positionDp = centerDp,
        thicknessDp = thicknessDp,
    )

    private fun horizontalFold(centerDp: Float = 350f, thicknessDp: Float = 24f) = FoldState(
        separating = true,
        axis = FoldAxis.Horizontal,
        positionDp = centerDp,
        thicknessDp = thicknessDp,
    )

    /* ---------------- 断点判定 ---------------- */

    @Test
    fun compact_isSinglePaneWithDrawer() {
        val layout = AdaptiveLayoutPolicy.resolve(WindowWidthSizeClass.Compact, null)
        assertEquals(PaneMode.Single, layout.paneMode)
        assertEquals(NavStyle.Drawer, layout.navStyle)
        assertEquals(SplitAxis.None, layout.splitAxis)
        assertEquals(1, layout.listColumns)
        assertEquals(false, layout.emptyDetailShowsOverview)
    }

    @Test
    fun wide_usesStandardSingleColumnListDetailWithOverview() {
        listOf(WindowWidthSizeClass.Medium, WindowWidthSizeClass.Expanded).forEach { width ->
            val layout = AdaptiveLayoutPolicy.resolve(width, null)
            assertEquals(PaneMode.ListDetail, layout.paneMode)
            assertEquals(1, layout.listColumns)
            assertEquals(true, layout.emptyDetailShowsOverview)
        }
    }

    @Test
    fun medium_isListDetailWithDrawer() {
        val layout = AdaptiveLayoutPolicy.resolve(WindowWidthSizeClass.Medium, null)
        assertEquals(PaneMode.ListDetail, layout.paneMode)
        assertEquals(NavStyle.Drawer, layout.navStyle)
    }

    @Test
    fun expanded_isListDetailWithRail() {
        val layout = AdaptiveLayoutPolicy.resolve(WindowWidthSizeClass.Expanded, null)
        assertEquals(PaneMode.ListDetail, layout.paneMode)
        assertEquals(NavStyle.Rail, layout.navStyle)
    }

    /* ---------------- 铰链感知 ---------------- */

    @Test
    fun verticalSeparatingFold_splitsLeftRight() {
        val layout = AdaptiveLayoutPolicy.resolve(WindowWidthSizeClass.Expanded, verticalFold())
        assertEquals(SplitAxis.Vertical, layout.splitAxis)
    }

    @Test
    fun horizontalSeparatingFold_splitsTopBottom() {
        val layout = AdaptiveLayoutPolicy.resolve(WindowWidthSizeClass.Expanded, horizontalFold())
        assertEquals(SplitAxis.Horizontal, layout.splitAxis)
    }

    @Test
    fun nonSeparatingFold_ignored() {
        val fold = verticalFold().copy(separating = false)
        val layout = AdaptiveLayoutPolicy.resolve(WindowWidthSizeClass.Expanded, fold)
        assertEquals(SplitAxis.None, layout.splitAxis)
    }

    @Test
    fun foldAxisNone_ignored() {
        val fold = FoldState(separating = true, axis = FoldAxis.None, positionDp = 0f, thicknessDp = 0f)
        val layout = AdaptiveLayoutPolicy.resolve(WindowWidthSizeClass.Expanded, fold)
        assertEquals(SplitAxis.None, layout.splitAxis)
    }

    @Test
    fun foldBounds_computedFromCenterAndThickness() {
        val fold = verticalFold(centerDp = 420f, thicknessDp = 20f)
        assertEquals(410f, fold.startDp, 0.01f)
        assertEquals(430f, fold.endDp, 0.01f)
    }

    /* ---------------- 竖向折痕的列表栏宽度 ---------------- */

    @Test
    fun verticalFold_listEndsAtHingeStart() {
        // 折痕中心 420dp、厚 20dp → 前缘 410dp；左侧有 88dp 导航栏 → 列表栏宽 322dp
        val width = AdaptiveLayoutPolicy.listEndForVerticalFold(
            fold = verticalFold(),
            railWidthDp = AdaptiveLayoutPolicy.RAIL_WIDTH_DP,
            availableWidthDp = 753f,
        )
        assertEquals(322f, width, 0.01f)
    }

    @Test
    fun verticalFold_listKeepsMinimumPaneWidth() {
        // 折痕过于靠左时，列表栏不低于最小宽度
        val width = AdaptiveLayoutPolicy.listEndForVerticalFold(
            fold = verticalFold(centerDp = 150f),
            railWidthDp = 0f,
            availableWidthDp = 753f,
        )
        assertEquals(AdaptiveLayoutPolicy.MIN_PANE_DP, width, 0.01f)
    }

    /* ---------------- 横向折痕的列表栏高度 ---------------- */

    @Test
    fun horizontalFold_listHeightEndsAtHingeTop() {
        // 折痕中心 350dp、厚 24dp → 前缘 338dp
        val height = AdaptiveLayoutPolicy.listHeightForHorizontalFold(
            fold = horizontalFold(),
            availableHeightDp = 700f,
        )
        assertEquals(338f, height, 0.01f)
    }

    @Test
    fun horizontalFold_listKeepsMinimumPaneHeight() {
        val height = AdaptiveLayoutPolicy.listHeightForHorizontalFold(
            fold = horizontalFold(centerDp = 80f),
            availableHeightDp = 700f,
        )
        assertEquals(AdaptiveLayoutPolicy.MIN_PANE_DP, height, 0.01f)
    }

    /* ---------------- 无折痕时的宽度分配 ---------------- */

    @Test
    fun noFold_listWidthFollowsWeight() {
        // 841dp 展开态（Pixel Fold）扣除 88dp 导航栏 = 753dp 可用
        val available = 753f
        val listWidth = AdaptiveLayoutPolicy.listWidthDp(available)
        val expected = available * AdaptiveLayoutPolicy.LIST_WEIGHT /
                (AdaptiveLayoutPolicy.LIST_WEIGHT + AdaptiveLayoutPolicy.DETAIL_WEIGHT)
        assertEquals(expected, listWidth, 0.01f)
        // 列表约占 45.5%，详情约占 54.5%
        assertEquals(342.27f, listWidth, 0.1f)
    }

    /* ---------------- 列表网格列数 ---------------- */

    @Test
    fun columnsFor_narrowPane_isOneColumn() {
        assertEquals(1, AdaptiveLayoutPolicy.columnsFor(340f))
        assertEquals(1, AdaptiveLayoutPolicy.columnsFor(200f))
    }

    @Test
    fun columnsFor_widePane_multiColumns() {
        assertEquals(2, AdaptiveLayoutPolicy.columnsFor(700f))
        assertEquals(3, AdaptiveLayoutPolicy.columnsFor(1100f))
    }

    @Test
    fun columnsFor_invalidWidth_isOneColumn() {
        assertEquals(1, AdaptiveLayoutPolicy.columnsFor(0f))
        assertEquals(1, AdaptiveLayoutPolicy.columnsFor(-100f))
    }
}
