package com.cloudtodo.android.ui.adaptive

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.domain.model.TaskFilter
import com.cloudtodo.android.ui.AppSection
import com.cloudtodo.android.ui.MainViewModel
import com.cloudtodo.android.ui.screens.FocusScreen
import com.cloudtodo.android.ui.screens.HabitScreen
import com.cloudtodo.android.ui.screens.TaskDetailPane
import com.cloudtodo.android.ui.screens.TaskListPane
import com.cloudtodo.android.ui.screens.SettingsScreen

/**
 * 宽屏根布局（折叠屏展开 / 平板）：
 *
 * - Medium（600–840dp）：`列表 | 右栏` 双栏，导航仍用模态抽屉。
 * - Expanded（≥840dp）：`导航栏 | 列表 | 右栏` 三栏，导航用常驻 NavigationRail。
 * - **右栏两态**：选中任务 → 任务详情（三栏：菜单 | 任务 | 详情）；
 *   未选中 → 「我的一天」面板（今日进度 + 今日任务 + 建议 + 已完成分组）。
 * - 存在**分隔型折痕**时，两个 pane 分别落在折痕两侧（竖向折痕 → 左右分栏，
 *   横向折痕 → 上下分栏），内容不会被物理折痕切断。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveHome(
    viewModel: MainViewModel,
    layout: AdaptiveLayout,
    fold: FoldState?,
    modifier: Modifier = Modifier,
    onLogout: () -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val state by viewModel.mainState.collectAsState()
    var showSettings by remember { mutableStateOf(false) }
    if (showSettings) {
        SettingsScreen(state = state, viewModel = viewModel, onBack = { showSettings = false }, onLogout = onLogout)
        return
    }
    if (state.section != AppSection.TASKS) {
        // 宽屏没有返回栈：系统返回键接管为「回到任务」，否则会直接退出应用。
        BackHandler { viewModel.setSection(AppSection.TASKS) }
        val featureContent: @Composable (Modifier) -> Unit = { paneModifier ->
            when (state.section) {
                AppSection.FOCUS -> FocusScreen(viewModel, onBack = { viewModel.setSection(AppSection.TASKS) }, modifier = paneModifier)
                AppSection.HABITS -> HabitScreen(viewModel, onBack = { viewModel.setSection(AppSection.TASKS) }, modifier = paneModifier)
                AppSection.TASKS -> Unit
            }
        }
        if (layout.navStyle == NavStyle.Rail) {
            Row(modifier = modifier.fillMaxSize()) {
                AdaptiveNavigationRail(
                    state = state,
                    viewModel = viewModel,
                    modifier = Modifier.width(AdaptiveLayoutPolicy.RAIL_WIDTH_DP.dp),
                )
                featureContent(Modifier.weight(1f))
            }
        } else {
            featureContent(modifier.fillMaxSize())
        }
        return
    }
    val selectedId by viewModel.selectedId.collectAsState()
    val detailTask by viewModel.detailTask.collectAsState()
    val detailSteps by viewModel.detailSteps.collectAsState()
    val detailAttachments by viewModel.detailAttachments.collectAsState()
    val myDayTasks by viewModel.myDayTasks.collectAsState()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalWidthDp = maxWidth.value
        val railWidthDp = if (layout.navStyle == NavStyle.Rail) {
            AdaptiveLayoutPolicy.RAIL_WIDTH_DP
        } else {
            0f
        }
        val availableWidthDp = totalWidthDp - railWidthDp

        // 右栏内容：选中任务 → 详情；未选中 → 「我的一天」面板。
        // 左右分栏与上下分栏（桌面半开模式）共用同一内容，仅外层布局不同；
        // bottomPane = true 时该 pane 位于横向折痕下方，需避让底部导航栏且顶栏不再重复避让状态栏。
        val rightPane: @Composable (Modifier, Boolean) -> Unit = { paneModifier, bottomPane ->
            val contentInsets = if (bottomPane) {
                WindowInsets.systemBars.only(WindowInsetsSides.Bottom)
            } else {
                ScaffoldDefaults.contentWindowInsets
            }
            val topBarInsets = if (bottomPane) {
                WindowInsets(0, 0, 0, 0)
            } else {
                TopAppBarDefaults.windowInsets
            }
            if (selectedId != null) {
                val displayedTask = detailTask.takeIf { it?.id == selectedId }
                TaskDetailPane(
                    task = displayedTask,
                    steps = detailSteps,
                    attachments = detailAttachments,
                    lists = state.lists,
                    tags = state.tags,
                    viewModel = viewModel,
                    modifier = paneModifier,
                    contentWindowInsets = contentInsets,
                    topBarWindowInsets = topBarInsets,
                    showBackButton = false,
                    onCollapse = { viewModel.selectTask(null) },
                    onStartFocus = { taskId ->
                        viewModel.startFocus("focus", taskId, false)
                        viewModel.setSection(AppSection.FOCUS)
                    },
                )
            } else {
                MyDayPane(
                    state = state,
                    myDayTasks = myDayTasks,
                    viewModel = viewModel,
                    modifier = paneModifier,
                    contentWindowInsets = contentInsets,
                    topBarWindowInsets = topBarInsets,
                    // 中栏正处于「我的一天」视图时不重复展示建议
                    showSuggestions = state.filter.filter != TaskFilter.MY_DAY,
                )
            }
        }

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
                    onOpenTask = { id ->
                        // 宽屏：再次点击已选中项 → 取消选中，右栏回到「我的一天」
                        viewModel.selectTask(if (id == selectedId) null else id)
                    },
                    onLogout = onLogout,
                    onOpenSettings = { showSettings = true },
                    onOpenFocus = { viewModel.setSection(AppSection.FOCUS) },
                    onOpenHabits = { viewModel.setSection(AppSection.HABITS) },
                )
                if (fold.thicknessDp > 0f) {
                    // 折痕本身留白，上下两个面板不跨过折痕
                    Spacer(Modifier.height(fold.thicknessDp.dp))
                }
                rightPane(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    true,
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
                    onOpenTask = { id ->
                        // 宽屏：再次点击已选中项 → 取消选中，右栏回到「我的一天」
                        viewModel.selectTask(if (id == selectedId) null else id)
                    },
                    onLogout = onLogout,
                    onOpenSettings = { showSettings = true },
                    onOpenFocus = { viewModel.setSection(AppSection.FOCUS) },
                    onOpenHabits = { viewModel.setSection(AppSection.HABITS) },
                )
                if (hingeGapDp > 0f) {
                    // 折痕本身留白，两侧内容不跨过折痕
                    Spacer(Modifier.width(hingeGapDp.dp))
                }
                rightPane(Modifier.weight(1f), false)
            }
        }
    }
}
