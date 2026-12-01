package com.cloudtodo.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.domain.model.TaskPriority
import com.cloudtodo.android.ui.MainUiState
import com.cloudtodo.android.ui.MainViewModel

@Composable
fun BatchBar(state: MainUiState, viewModel: MainViewModel) {
    var action by remember { mutableStateOf<String?>(null) }
    var selectedList by remember { mutableStateOf<String?>(null) }
    var listChosen by remember { mutableStateOf(false) }
    var selectedTags by remember { mutableStateOf(setOf<String>()) }
    var selectedPriority by remember { mutableStateOf<TaskPriority?>(null) }
    val count = state.selectedTaskIds.size

    Surface(tonalElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("已选 $count 项", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = viewModel::selectAllVisible) { Text(if (count == state.tasks.size) "取消全选" else "全选") }
                TextButton(onClick = viewModel::exitSelectionMode) { Text("退出") }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                item { TextButton(onClick = { viewModel.batchTasks("COMPLETE") }) { Text("完成") } }
                item { TextButton(onClick = { viewModel.batchTasks("REOPEN") }) { Text("重开") } }
                item { TextButton(onClick = { action = "DELETE" }) { Text("删除") } }
                item { TextButton(onClick = { action = "MOVE" }) { Text("移动") } }
                item { TextButton(onClick = { action = "ADD_TAG" }) { Text("加标签") } }
                item { TextButton(onClick = { action = "REMOVE_TAG" }) { Text("移除标签") } }
                item { TextButton(onClick = { action = "SET_PRIORITY" }) { Text("优先级") } }
            }
        }
    }

    if (action == "DELETE") {
        AlertDialog(
            onDismissRequest = { action = null },
            title = { Text("批量删除") },
            text = { Text("确定删除选中的 $count 个任务吗？删除后可批量重开或在回收站恢复。") },
            confirmButton = { TextButton(onClick = { viewModel.batchTasks("DELETE"); action = null }) { Text("删除") } },
            dismissButton = { TextButton(onClick = { action = null }) { Text("取消") } },
        )
    }
    if (action == "MOVE") {
        AlertDialog(
            onDismissRequest = { action = null },
            title = { Text("移动到清单") },
            text = {
                Column {
                    TextButton(onClick = { selectedList = null; listChosen = true }) { Text("未归类") }
                    state.lists.forEach { list ->
                        TextButton(onClick = { selectedList = list.id; listChosen = true }) { Text("${list.icon ?: "📄"} ${list.name}") }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = listChosen, onClick = {
                    viewModel.batchTasks("MOVE", listId = selectedList); action = null
                }) { Text("移动") }
            },
            dismissButton = { TextButton(onClick = { action = null }) { Text("取消") } },
        )
    }
    if (action == "ADD_TAG" || action == "REMOVE_TAG") {
        AlertDialog(
            onDismissRequest = { action = null },
            title = { Text(if (action == "ADD_TAG") "添加标签" else "移除标签") },
            text = {
                Column {
                    state.tags.forEach { tag ->
                        FilterChip(
                            selected = tag.id in selectedTags,
                            onClick = { selectedTags = if (tag.id in selectedTags) selectedTags - tag.id else selectedTags + tag.id },
                            label = { Text("# ${tag.name}") },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = selectedTags.isNotEmpty(), onClick = {
                    viewModel.batchTasks(action!!, tagIds = selectedTags.toList()); action = null; selectedTags = emptySet()
                }) { Text("应用") }
            },
            dismissButton = { TextButton(onClick = { action = null }) { Text("取消") } },
        )
    }
    if (action == "SET_PRIORITY") {
        AlertDialog(
            onDismissRequest = { action = null },
            title = { Text("设置优先级") },
            text = {
                Column {
                    TaskPriority.entries.forEach { priority ->
                        FilterChip(
                            selected = selectedPriority == priority,
                            onClick = { selectedPriority = priority },
                            label = { Text(priority.label) },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = selectedPriority != null, onClick = {
                    viewModel.batchTasks("SET_PRIORITY", priority = selectedPriority); action = null
                }) { Text("应用") }
            },
            dismissButton = { TextButton(onClick = { action = null }) { Text("取消") } },
        )
    }
}
