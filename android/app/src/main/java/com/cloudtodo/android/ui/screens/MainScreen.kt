package com.cloudtodo.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.data.local.db.entity.ListEntity
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.domain.model.FilterSpec
import com.cloudtodo.android.domain.model.TaskFilter
import com.cloudtodo.android.ui.MainUiState
import com.cloudtodo.android.ui.MainViewModel
import com.cloudtodo.android.util.DateUtils
import kotlinx.coroutines.launch

/**
 * 主界面：抽屉导航（智能列表 + 用户清单）+ 任务列表。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    onOpenTask: (String) -> Unit,
    onLogout: () -> Unit,
) {
    val drawerState = androidx.compose.material3.rememberDrawerState(
        androidx.compose.material3.DrawerValue.Closed,
    )
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddDialog by remember { mutableStateOf(false) }
    var showClearCompletedDialog by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                DrawerContent(
                    state = state,
                    currentKey = state.filter.key,
                    onSelect = { spec ->
                        viewModel.setFilter(spec)
                        scope.launch { drawerState.close() }
                    },
                    onCreateList = { showAddDialog = true },
                    onRenameList = { id, name -> viewModel.renameList(id, name) },
                    onDeleteList = { id -> viewModel.deleteList(id) },
                    onLogout = onLogout,
                )
            }
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(filterTitle(state.filter))
                            Text(
                                text = state.lastSyncText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Text("☰", style = MaterialTheme.typography.titleLarge)
                        }
                    },
                    actions = {
                        IconButton(onClick = viewModel::syncNow) {
                            Icon(Icons.Filled.Sync, contentDescription = "同步")
                        }
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("清除已完成任务") },
                                onClick = {
                                    menuExpanded = false
                                    showClearCompletedDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("退出登录") },
                                onClick = {
                                    menuExpanded = false
                                    onLogout()
                                },
                            )
                        }
                    },
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { showAddDialog = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("添加任务") },
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { padding ->
            TaskListContent(
                state = state,
                modifier = Modifier.padding(padding),
                onToggleComplete = { viewModel.setCompleted(it.id, !it.completed) },
                onToggleImportant = { viewModel.setImportant(it.id, !it.important) },
                onOpenTask = onOpenTask,
            )
        }
    }

    if (showAddDialog) {
        val isListView = state.filter.filter == TaskFilter.LIST
        AddTaskDialog(
            initialListId = if (isListView) state.filter.listId else null,
            lists = state.lists,
            onDismiss = { showAddDialog = false },
            onConfirm = { title, listId ->
                viewModel.createTask(title, listId)
                showAddDialog = false
            },
        )
    }

    if (showClearCompletedDialog) {
        AlertDialog(
            onDismissRequest = { showClearCompletedDialog = false },
            title = { Text("清除已完成任务") },
            text = { Text("将删除所有已完成的任务（会同步到其他设备），确定吗？") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearCompleted()
                    showClearCompletedDialog = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showClearCompletedDialog = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun filterTitle(spec: FilterSpec): String {
    if (spec.filter == TaskFilter.LIST) return "清单任务"
    return spec.filter.label
}

/* ---------------- 抽屉 ---------------- */

@Composable
private fun DrawerContent(
    state: MainUiState,
    currentKey: String,
    onSelect: (FilterSpec) -> Unit,
    onCreateList: () -> Unit,
    onRenameList: (String, String) -> Unit,
    onDeleteList: (String) -> Unit,
    onLogout: () -> Unit,
) {
    Column(modifier = Modifier.padding(vertical = 12.dp)) {
        Text(
            "CloudTodo",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
        Text(
            "智能列表",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
        listOf(
            TaskFilter.MY_DAY,
            TaskFilter.IMPORTANT,
            TaskFilter.PLANNED,
            TaskFilter.ALL,
            TaskFilter.COMPLETED,
        ).forEach { filter ->
            NavigationDrawerItem(
                label = { Text(filter.label) },
                icon = { Text(filter.icon) },
                selected = currentKey == filter.name,
                onClick = { onSelect(FilterSpec(filter)) },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "清单",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = onCreateList) {
                Icon(Icons.Filled.Add, contentDescription = "新建清单")
            }
        }
        if (state.lists.isEmpty()) {
            Text(
                "暂无清单，点击 + 新建",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
        state.lists.forEach { list ->
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavigationDrawerItem(
                    label = { Text(list.name) },
                    icon = { Text("📂") },
                    selected = currentKey == "list:${list.id}",
                    onClick = { onSelect(FilterSpec(TaskFilter.LIST, list.id)) },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onRenameList(list.id, list.name) }) {
                    Icon(Icons.Filled.Edit, contentDescription = "重命名", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onDeleteList(list.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "删除", modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "存储: " + when (state.storageType) {
                "MINIO" -> "MinIO 对象存储"
                "LOCAL" -> "本地磁盘"
                else -> "检测中…"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        NavigationDrawerItem(
            label = { Text("退出登录") },
            icon = { Text("🚪") },
            selected = false,
            onClick = onLogout,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

/* ---------------- 任务列表 ---------------- */

@Composable
private fun TaskListContent(
    state: MainUiState,
    modifier: Modifier = Modifier,
    onToggleComplete: (TaskEntity) -> Unit,
    onToggleImportant: (TaskEntity) -> Unit,
    onOpenTask: (String) -> Unit,
) {
    val tasks = state.tasks
    if (tasks.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when (state.filter.filter) {
                        TaskFilter.MY_DAY -> "☀"
                        TaskFilter.IMPORTANT -> "★"
                        TaskFilter.PLANNED -> "📅"
                        TaskFilter.COMPLETED -> "✅"
                        else -> "📋"
                    },
                    style = MaterialTheme.typography.displayLarge,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "暂无任务，点击右下角添加",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(tasks, key = { it.id }) { task ->
            TaskRow(
                task = task,
                onToggleComplete = { onToggleComplete(task) },
                onToggleImportant = { onToggleImportant(task) },
                onClick = { onOpenTask(task.id) },
            )
        }
    }
}

@Composable
private fun TaskRow(
    task: TaskEntity,
    onToggleComplete: () -> Unit,
    onToggleImportant: () -> Unit,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onToggleComplete, modifier = Modifier.size(28.dp)) {
                if (task.completed) {
                    Icon(
                        Icons.Outlined.CheckCircle,
                        contentDescription = "已完成",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Icon(
                        Icons.Outlined.Circle,
                        contentDescription = "未完成",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                    color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                val chips = buildTaskChips(task)
                if (chips.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chips.forEach { (text, color) ->
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelSmall,
                                color = color,
                            )
                        }
                    }
                }
            }
            if (task.important) {
                Text("★", color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

@Composable
private fun buildTaskChips(task: TaskEntity): List<Pair<String, Color>> {
    val chips = mutableListOf<Pair<String, Color>>()
    val today = DateUtils.today()
    if (!task.myDayDate.isNullOrBlank() && task.myDayDate!! <= today) {
        chips += "☀ 我的一天" to MaterialTheme.colorScheme.primary
    }
    if (!task.dueDate.isNullOrBlank()) {
        val overdue = DateUtils.isOverdue(task.dueDate!!, today)
        chips += ("📅 " + DateUtils.formatDue(task.dueDate, today)) to
            if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    }
    if (!task.reminderAt.isNullOrBlank()) {
        chips += "⏰ " + DateUtils.formatReminderTime(task.reminderAt) to MaterialTheme.colorScheme.onSurfaceVariant
    }
    if (task.repeatType != "NONE") {
        chips += "🔁" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    return chips
}

/* ---------------- 新建任务对话框 ---------------- */

@Composable
private fun AddTaskDialog(
    initialListId: String?,
    lists: List<ListEntity>,
    onDismiss: () -> Unit,
    onConfirm: (String, String?) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var listId by remember { mutableStateOf(initialListId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加任务") },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("任务标题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (lists.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("所属清单", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    Column {
                        lists.forEach { list ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { listId = list.id }
                                    .padding(vertical = 4.dp),
                            ) {
                                Checkbox(checked = listId == list.id, onCheckedChange = { listId = list.id })
                                Text(list.name)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title, listId) },
                enabled = title.isNotBlank(),
            ) { Text("添加") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
