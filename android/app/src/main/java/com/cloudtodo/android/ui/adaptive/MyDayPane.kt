package com.cloudtodo.android.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.domain.model.MyDayStats
import com.cloudtodo.android.ui.MainUiState
import com.cloudtodo.android.ui.MainViewModel
import com.cloudtodo.android.ui.screens.GroupHeader
import com.cloudtodo.android.ui.screens.TaskRow
import com.cloudtodo.android.util.DateUtils
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * 「我的一天」面板（宽屏右栏，折叠屏展开 / 平板未选中任务时展示）。
 *
 * 结构（对齐 docs/prototype/android 原型）：
 * - 今日进度卡：完成 X / 共 Y + 进度条 + 剩余待办提示
 * - 待完成：今日未完成任务（勾选完成、点击打开详情）
 * - 建议：重要或今天截止但未加入我的一天，一键加入（中栏已在「我的一天」视图时由调用方隐藏）
 * - 已完成 (N)：今日完成任务分组收纳
 *
 * 数据来自 [MainViewModel.myDayTasks]（今日任务全集，含已完成）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyDayPane(
    state: MainUiState,
    myDayTasks: List<TaskEntity>,
    selectedTaskId: String?,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    topBarWindowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    showSuggestions: Boolean = true,
) {
    val stats = remember(myDayTasks) { MyDayStats.of(myDayTasks, DateUtils.today()) }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = contentWindowInsets,
        topBar = {
            TopAppBar(
                windowInsets = topBarWindowInsets,
                title = {
                    Column {
                        Text("☀ 我的一天")
                        Text(
                            text = todayLabel(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 今日进度卡
            item(key = "progress") {
                MyDayProgressCard(stats)
            }

            if (stats.pending.isEmpty() && stats.completed.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("☀", style = MaterialTheme.typography.displayLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "今天还没有任务\n在中间列表添加，或从下方建议加入",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 待完成
            if (stats.pending.isNotEmpty()) {
                item(key = "pending-header") { GroupHeader("待完成") }
                items(stats.pending, key = { it.id }) { task ->
                    TaskRow(
                        task = task,
                        inTrash = false,
                        tags = state.tags,
                        selected = task.id == selectedTaskId,
                        onToggleComplete = { viewModel.setCompleted(task.id, !task.completed) },
                        onToggleImportant = { viewModel.setImportant(task.id, !task.important) },
                        onDelete = { viewModel.deleteTask(task.id) },
                        onRestore = {},
                        onPermanentDelete = {},
                        onClick = { viewModel.selectTask(task.id) },
                    )
                }
            }

            // 建议（中栏正处于「我的一天」视图时不重复展示）
            if (showSuggestions && state.suggestions.isNotEmpty()) {
                item(key = "suggest") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "💡 建议（重要或今天截止的任务）",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            state.suggestions.take(5).forEach { task ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = (if (task.important) "⭐ " else "") + task.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (!task.dueDate.isNullOrBlank()) {
                                        Text(
                                            text = DateUtils.formatDue(task.dueDate),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (DateUtils.isOverdue(task.dueDate)) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    TextButton(onClick = {
                                        viewModel.setMyDay(task.id, DateUtils.today())
                                    }) { Text("＋ 加入") }
                                }
                            }
                        }
                    }
                }
            }

            // 已完成分组
            if (stats.completed.isNotEmpty()) {
                item(key = "completed-header") {
                    GroupHeader("已完成 (${stats.completed.size})")
                }
                items(stats.completed, key = { it.id }) { task ->
                    TaskRow(
                        task = task,
                        inTrash = false,
                        tags = state.tags,
                        selected = task.id == selectedTaskId,
                        onToggleComplete = { viewModel.setCompleted(task.id, !task.completed) },
                        onToggleImportant = { viewModel.setImportant(task.id, !task.important) },
                        onDelete = { viewModel.deleteTask(task.id) },
                        onRestore = {},
                        onPermanentDelete = {},
                        onClick = { viewModel.selectTask(task.id) },
                    )
                }
            }
        }
    }
}

/** 今日进度卡：完成数 / 总数 + 进度条 + 剩余提示 */
@Composable
private fun MyDayProgressCard(stats: MyDayStats) {
    val fraction = if (stats.total > 0) stats.completedCount.toFloat() / stats.total else 0f
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("今日进度", style = MaterialTheme.typography.titleSmall)
                Text(
                    "${stats.completedCount} / ${stats.total}",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = MaterialTheme.colorScheme.tertiary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = when {
                    stats.total == 0 -> "今天还没有安排任务"
                    stats.pendingCount == 0 -> "今天的任务都完成了 🎉"
                    stats.overdueCount > 0 -> "还有 ${stats.pendingCount} 个任务待完成，${stats.overdueCount} 个已逾期"
                    else -> "还有 ${stats.pendingCount} 个任务待完成"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 顶栏日期副标题：11月25日 周三 */
private fun todayLabel(today: String = DateUtils.today()): String {
    val date = runCatching { LocalDate.parse(today) }.getOrNull() ?: return today
    val week = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)
    return "${date.monthValue}月${date.dayOfMonth}日 $week"
}
