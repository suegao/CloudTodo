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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import com.cloudtodo.android.util.DateUtils
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * 宽屏未选中任务时的右栏：只展示今日进度、建议与添加入口，
 * 不再复制中间列表的任务，避免同一任务出现两次。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyDayPane(
    state: MainUiState,
    myDayTasks: List<TaskEntity>,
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
                        Text(todayLabel(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    TextButton(onClick = viewModel::requestAddTask) { Text("添加") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "progress") { MyDayProgressCard(stats) }
            item(key = "add") {
                FilledTonalButton(onClick = viewModel::requestAddTask, modifier = Modifier.fillMaxWidth()) {
                    Text("＋ 添加今天的任务")
                }
            }
            if (showSuggestions && state.suggestions.isNotEmpty()) {
                item(key = "suggest") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text("💡 建议 · 重要或今天截止", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            state.suggestions.take(5).forEach { task ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(task.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    if (!task.dueDate.isNullOrBlank()) {
                                        Text(DateUtils.formatDue(task.dueDate), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    TextButton(onClick = { viewModel.setMyDay(task.id, DateUtils.today()) }) { Text("＋ 加入") }
                                }
                            }
                        }
                    }
                }
            }
            if (stats.total == 0) {
                item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(top = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("☀", style = MaterialTheme.typography.displaySmall)
                        Text("今天还没有安排任务", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun MyDayProgressCard(stats: MyDayStats) {
    val fraction = if (stats.total > 0) stats.completedCount.toFloat() / stats.total else 0f
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("今日进度", style = MaterialTheme.typography.titleSmall)
                Text("${stats.completedCount} / ${stats.total}", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = MaterialTheme.colorScheme.tertiary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                when {
                    stats.total == 0 -> "今天还没有安排任务"
                    stats.pendingCount == 0 -> "今天的任务都完成了"
                    stats.overdueCount > 0 -> "还有 ${stats.pendingCount} 个任务待完成，${stats.overdueCount} 个已逾期"
                    else -> "还有 ${stats.pendingCount} 个任务待完成"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun todayLabel(today: String = DateUtils.today()): String {
    val date = runCatching { LocalDate.parse(today) }.getOrNull() ?: return today
    val week = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)
    return "${date.monthValue}月${date.dayOfMonth}日 $week"
}
