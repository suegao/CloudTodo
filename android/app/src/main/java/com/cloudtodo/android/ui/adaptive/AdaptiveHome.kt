package com.cloudtodo.android.ui.adaptive

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.ui.MainViewModel
import com.cloudtodo.android.ui.screens.TaskDetailPane
import com.cloudtodo.android.ui.screens.TaskListPane

/**
 * 宽屏根布局（折叠屏展开 / 平板）：
 *
 * - Medium（600–840dp）：`列表 | 详情` 双栏，导航仍用模态抽屉。
 * - Expanded（≥840dp）：`导航栏 | 列表 | 详情` 三栏，导航用常驻 NavigationRail。
 * - 存在**分隔型折痕**时，两个 pane 分别落在折痕两侧（竖向折痕 → 左右分栏，
 *   横向折痕 → 上下分栏），内容不会被折痕切断。
 */
@Composable
fun AdaptiveHome(
    viewModel: MainViewModel,
    layout: AdaptiveLayout,
    fold: FoldState?,
    modifier: Modifier = Modifier,
    onLogout: () -> Unit,
) {
    val state by viewModel.mainState.collectAsState()
    val selectedId by viewModel.selectedId.collectAsState()
    val detailTask by viewModel.detailTask.collectAsState()
    val detailSteps by viewModel.detailSteps.collectAsState()
    val detailAttachments by viewModel.detailAttachments.collectAsState()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalWidthDp = maxWidth.value
        val railWidthDp = if (layout.navStyle == NavStyle.Rail) {
            AdaptiveLayoutPolicy.RAIL_WIDTH_DP
        } else {
            0f
        }
        val availableWidthDp = totalWidthDp - railWidthDp

        if (layout.splitAxis == SplitAxis.Horizontal && fold != null) {
            /* ---- 半开桌面模式：横向折痕 → 上下分栏 ---- */
            val topHeightDp = AdaptiveLayoutPolicy.listHeightForHorizontalFold(fold, maxHeight.value)
            Column(modifier = Modifier.fillMaxSize()) {
                TaskListPane(
                    state = state,
                    viewModel = viewModel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(topHeightDp.dp),
                    selectedTaskId = selectedId,
                    onOpenTask = { viewModel.selectTask(it) },
                    onLogout = onLogout,
                )
                if (fold.thicknessDp > 0f) {
                    // 折痕本身留白，上下两个面板不跨过折痕
                    Spacer(Modifier.height(fold.thicknessDp.dp))
                }
                TaskDetailPane(
                    task = detailTask,
                    steps = detailSteps,
                    attachments = detailAttachments,
                    lists = state.lists,
                    viewModel = viewModel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    // 下半屏顶部就是折痕，不再重复避让状态栏；底部仍避让导航栏
                    contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Bottom),
                    topBarWindowInsets = WindowInsets(0, 0, 0, 0),
                    showBackButton = false,
                )
            }
        } else {
            /* ---- 左右分栏（默认 / 竖向折痕） ---- */
            val listWidthDp: Float
            val hingeGapDp: Float
            if (layout.splitAxis == SplitAxis.Vertical && fold != null) {
                listWidthDp = AdaptiveLayoutPolicy.listEndForVerticalFold(
                    fold = fold,
                    railWidthDp = railWidthDp,
                    availableWidthDp = availableWidthDp,
                )
                hingeGapDp = fold.thicknessDp
            } else {
                listWidthDp = AdaptiveLayoutPolicy.listWidthDp(availableWidthDp, layout.listWeight)
                hingeGapDp = 0f
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (layout.navStyle == NavStyle.Rail) {
                    AdaptiveNavigationRail(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier.width(AdaptiveLayoutPolicy.RAIL_WIDTH_DP.dp),
                    )
                }
                TaskListPane(
                    state = state,
                    viewModel = viewModel,
                    modifier = Modifier.width(listWidthDp.dp),
                    selectedTaskId = selectedId,
                    onOpenTask = { viewModel.selectTask(it) },
                    onLogout = onLogout,
                )
                if (hingeGapDp > 0f) {
                    // 折痕本身留白，两侧内容不跨过折痕
                    Spacer(Modifier.width(hingeGapDp.dp))
                }
                TaskDetailPane(
                    task = detailTask,
                    steps = detailSteps,
                    attachments = detailAttachments,
                    lists = state.lists,
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f),
                    showBackButton = false,
                )
            }
        }
    }
}
