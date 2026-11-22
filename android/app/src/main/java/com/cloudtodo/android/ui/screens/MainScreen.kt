package com.cloudtodo.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.cloudtodo.android.data.local.db.entity.FolderEntity
import com.cloudtodo.android.data.local.db.entity.ListEntity
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.domain.model.FilterSpec
import com.cloudtodo.android.domain.model.TaskFilter
import com.cloudtodo.android.ui.MainUiState
import com.cloudtodo.android.ui.MainViewModel
import com.cloudtodo.android.ui.SortMode
import com.cloudtodo.android.ui.adaptive.AdaptiveLayoutPolicy
import com.cloudtodo.android.util.DateUtils
import kotlinx.coroutines.launch

/**
 * 主界面（紧凑屏入口）：抽屉导航（智能列表 + 分组清单）+ 任务列表 + 建议区 + 回收站。
 */
@Composable
fun MainScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    onOpenTask: (String) -> Unit,
    onLogout: () -> Unit,
) {
    TaskListPane(
        state = state,
        viewModel = viewModel,
        onOpenTask = onOpenTask,
        onLogout = onLogout,
    )
}

/**
 * 任务列表面板。宽屏（折叠屏展开 / 平板）下作为左栏复用，见 ui/adaptive/AdaptiveHome.kt。
 *
 * @param selectedTaskId 双栏模式下高亮显示的任务 id；null 表示不高亮。
 * @param contentWindowInsets Scaffold 内容区的系统栏 inset。
 * @param topBarWindowInsets 顶栏自身的系统栏 inset。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskListPane(
    state: MainUiState,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    topBarWindowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    selectedTaskId: String? = null,
    onOpenTask: (String) -> Unit,
    onLogout: () -> Unit,
) {
    val drawerState = androidx.compose.material3.rememberDrawerState(
        androidx.compose.material3.DrawerValue.Closed,
    )
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddDialog by remember { mutableStateOf(false) }
    /** 日历点选新建的预填（日期/起止时间），null = 普通添加 */
    var addPrefill by remember { mutableStateOf<TaskPrefill?>(null) }
    var showClearCompletedDialog by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchKeyword by remember { mutableStateOf("") }
    var searchIncludeCompleted by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showListDialog by remember { mutableStateOf(false) }
    /** 正在编辑的清单；null = 新建清单 */
    var editingList by remember { mutableStateOf<ListEntity?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    ModalNavigationDrawer(
        modifier = modifier,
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
                    onCreateList = {
                        // 修复：新建清单应打开「清单编辑」弹窗（此前误开添加任务对话框）
                        editingList = null
                        showListDialog = true
                    },
                    onCreateFolder = { viewModel.createFolder(it) },
                    onRenameFolder = { id, name -> viewModel.renameFolder(id, name) },
                    onDeleteFolder = { id -> viewModel.deleteFolder(id) },
                    onEditList = {
                        editingList = it
                        showListDialog = true
                    },
                    onLogout = onLogout,
                )
            }
        },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = contentWindowInsets,
            topBar = {
                TopAppBar(
                    windowInsets = topBarWindowInsets,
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
                        IconButton(onClick = { showSearch = !showSearch }) {
                            Icon(Icons.Filled.Search, contentDescription = "搜索")
                        }
                        IconButton(onClick = { sortMenuExpanded = true }) {
                            Icon(Icons.Filled.Sort, contentDescription = "排序")
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                        ) {
                            SortMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = { Text(mode.label) },
                                    leadingIcon = {
                                        if (mode == state.sortMode) Text("✓") else Text(" ")
                                    },
                                    onClick = {
                                        viewModel.setSortMode(mode)
                                        sortMenuExpanded = false
                                    },
                                )
                            }
                        }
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
                if (state.filter.filter != TaskFilter.TRASH) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            addPrefill = null
                            showAddDialog = true
                        },
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = { Text("添加任务") },
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { padding ->
            Column(modifier = Modifier.padding(padding)) {
                // 搜索栏
                if (showSearch) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = searchKeyword,
                            onValueChange = { searchKeyword = it },
                            placeholder = { Text("搜索任务标题") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchKeyword.isNotEmpty()) {
                                    IconButton(onClick = {
                                        searchKeyword = ""
                                        viewModel.setFilter(FilterSpec(TaskFilter.ALL))
                                    }) {
                                        Icon(Icons.Filled.Clear, contentDescription = "清空")
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = searchIncludeCompleted,
                                onCheckedChange = {
                                    searchIncludeCompleted = it
                                    if (searchKeyword.isNotBlank()) {
                                        viewModel.search(searchKeyword, it)
                                    }
                                },
                            )
                            Text("含已完成", style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.width(4.dp))
                        TextButton(
                            onClick = { viewModel.search(searchKeyword, searchIncludeCompleted) },
                            enabled = searchKeyword.isNotBlank(),
                        ) { Text("搜索") }
                    }
                }
                TaskListContent(
                    state = state,
                    modifier = Modifier,
                    selectedTaskId = selectedTaskId,
                    onToggleComplete = { viewModel.setCompleted(it.id, !it.completed) },
                    onToggleImportant = { viewModel.setImportant(it.id, !it.important) },
                    onAddToMyDay = { viewModel.setMyDay(it.id, DateUtils.today()) },
                    onRestore = { viewModel.restoreTask(it.id) },
                    onPermanentDelete = { viewModel.deleteTaskPermanent(it.id) },
                    onOpenTask = onOpenTask,
                    onCreateAt = { date, time, endTime ->
                        addPrefill = TaskPrefill(date, time, endTime)
                        showAddDialog = true
                    },
                )
            }
        }
    }

    if (showAddDialog) {
        val isListView = state.filter.filter == TaskFilter.LIST
        AddTaskDialog(
            initialListId = if (isListView) state.filter.listId else null,
            lists = state.lists,
            prefill = addPrefill,
            smartCreate = { text, listChoice ->
                viewModel.createTaskSmart(
                    text,
                    chosenListId = listChoice,
                    prefillDueDate = addPrefill?.date,
                    prefillDueTime = addPrefill?.time,
                    prefillDueEndTime = addPrefill?.endTime,
                )
            },
            plainCreate = { title, listId, date, time, endTime ->
                viewModel.createTask(title, listId, date, time, endTime)
            },
            onDismiss = {
                showAddDialog = false
                addPrefill = null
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

    // 清单编辑对话框（名称/分组/颜色/图标）；editingList = null 时为新建模式
    if (showListDialog) {
        ListEditDialog(
            list = editingList,
            folders = state.folders,
            onDismiss = { showListDialog = false },
            onConfirm = { name, folderId, color, icon ->
                val current = editingList
                if (current == null) {
                    viewModel.createList(name, folderId, color, icon)
                } else {
                    viewModel.updateList(current.id, name, folderId, color, icon)
                }
                showListDialog = false
            },
            onDelete = {
                editingList?.let { viewModel.deleteList(it.id) }
                showListDialog = false
            },
        )
    }
}

@Composable
private fun filterTitle(spec: FilterSpec): String {
    if (spec.filter == TaskFilter.LIST) return "清单任务"
    if (spec.filter == TaskFilter.SEARCH) return "搜索: ${spec.keyword}"
    return spec.filter.label
}

/* ---------------- 抽屉 ---------------- */

@Composable
private fun DrawerContent(
    state: MainUiState,
    currentKey: String,
    onSelect: (FilterSpec) -> Unit,
    onCreateList: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onEditList: (ListEntity) -> Unit,
    onLogout: () -> Unit,
) {
    var showFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    Column(modifier = Modifier.padding(vertical = 12.dp)) {
        Text(
            "CloudTodo",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
        // 智能列表（含计数角标）
        val badgeCounts = mapOf(
            TaskFilter.MY_DAY to state.counts.myDay,
            TaskFilter.IMPORTANT to state.counts.important,
            TaskFilter.COMPLETED to state.counts.completed,
            TaskFilter.TRASH to state.counts.trash,
        )
        listOf(
            TaskFilter.MY_DAY, TaskFilter.IMPORTANT, TaskFilter.PLANNED, TaskFilter.CALENDAR,
            TaskFilter.ALL, TaskFilter.COMPLETED, TaskFilter.TRASH,
        ).forEach { filter ->
            NavigationDrawerItem(
                label = { Text(filter.label) },
                icon = { Text(filter.icon) },
                badge = {
                    val count = badgeCounts[filter] ?: 0
                    if (count > 0) {
                        Text(
                            count.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                selected = currentKey == filter.name,
                onClick = { onSelect(FilterSpec(filter)) },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }

        // 清单区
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
            Row {
                IconButton(onClick = { showFolderDialog = true }) {
                    Text("📁＋", style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(onClick = onCreateList) {
                    Icon(Icons.Filled.Add, contentDescription = "新建清单")
                }
            }
        }

        // 分组清单
        val folders = state.folders
        val lists = state.lists
        folders.forEach { folder ->
            val folderLists = lists.filter { it.folderId == folder.id }
            Row(
                modifier = Modifier.padding(start = 24.dp, top = 4.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "📁 ${folder.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onRenameFolder(folder.id, folder.name) }) {
                    Icon(Icons.Filled.Edit, contentDescription = "重命名分组", modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { onDeleteFolder(folder.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "删除分组", modifier = Modifier.size(16.dp))
                }
            }
            folderLists.forEach { list ->
                ListDrawerItem(
                    list = list,
                    selected = currentKey == "list:${list.id}",
                    onSelect = { onSelect(FilterSpec(TaskFilter.LIST, list.id)) },
                    onEdit = { onEditList(list) },
                )
            }
            if (folderLists.isEmpty()) {
                Text(
                    "空分组",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 36.dp),
                )
            }
        }

        // 未分组
        val ungrouped = lists.filter { l ->
            l.folderId == null || folders.none { it.id == l.folderId }
        }
        if (ungrouped.isNotEmpty()) {
            Text(
                "未分组",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            ungrouped.forEach { list ->
                ListDrawerItem(
                    list = list,
                    selected = currentKey == "list:${list.id}",
                    onSelect = { onSelect(FilterSpec(TaskFilter.LIST, list.id)) },
                    onEdit = { onEditList(list) },
                )
            }
        }
        if (lists.isEmpty() && folders.isEmpty()) {
            Text(
                "暂无清单，点击 + 新建",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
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

    if (showFolderDialog) {
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text("新建分组") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("分组名称") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newFolderName.isNotBlank()) {
                            onCreateFolder(newFolderName.trim())
                            newFolderName = ""
                        }
                        showFolderDialog = false
                    },
                ) { Text("创建") }
            },
            dismissButton = {
                TextButton(onClick = { showFolderDialog = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ListDrawerItem(
    list: ListEntity,
    selected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavigationDrawerItem(
            label = { Text("${list.icon ?: "📄"} ${list.name}") },
            selected = selected,
            onClick = onSelect,
            modifier = Modifier.weight(1f),
        )
        if (!list.color.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(10.dp)
                    .background(
                        color = runCatching { Color(android.graphics.Color.parseColor(list.color)) }.getOrDefault(MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(5.dp),
                    ),
            )
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.Edit, contentDescription = "编辑清单", modifier = Modifier.size(16.dp))
        }
    }
}

/** 清单编辑对话框：名称 / 分组 / 颜色 / 图标；list = null 时为「新建清单」 */
@Composable
private fun ListEditDialog(
    list: ListEntity?,
    folders: List<FolderEntity>,
    onDismiss: () -> Unit,
    onConfirm: (String, String?, String?, String?) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember(list?.id) { mutableStateOf(list?.name ?: "") }
    var folderId by remember(list?.id) { mutableStateOf(list?.folderId) }
    var color by remember(list?.id) { mutableStateOf(list?.color ?: "#2564CF") }
    var icon by remember(list?.id) { mutableStateOf(list?.icon ?: "📋") }
    val emojiCategories = com.cloudtodo.android.domain.model.EmojiIcons.categories
    var emojiCategoryIndex by remember { mutableStateOf(0) }
    val colors = listOf("#2564CF", "#107C10", "#D13438", "#FFB900", "#8764B8", "#00B7C3", "#E86A92", "#7A7574")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (list == null) "新建清单" else "编辑清单") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("清单名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Text("所属分组", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { folderId = null }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = folderId == null, onCheckedChange = { folderId = null })
                    Text("未分组")
                }
                folders.forEach { folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { folderId = folder.id }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = folderId == folder.id, onCheckedChange = { folderId = folder.id })
                        Text("📁 ${folder.name}")
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("图标（${com.cloudtodo.android.domain.model.EmojiIcons.VERSION}）", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                // 分类 chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(emojiCategories) { index, cat ->
                        FilterChip(
                            selected = emojiCategoryIndex == index,
                            onClick = { emojiCategoryIndex = index },
                            label = { Text(cat.name, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                // 当前分类图标网格
                val currentIcons = emojiCategories.getOrNull(emojiCategoryIndex)?.icons ?: emptyList()
                LazyRow(
                    modifier = Modifier.height(80.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(currentIcons) { e ->
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(
                                    color = if (e == icon) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .clickable { icon = e },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(e, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("主题色", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colors.forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .background(
                                    color = runCatching { Color(android.graphics.Color.parseColor(c)) }.getOrDefault(Color.Gray),
                                    shape = RoundedCornerShape(15.dp),
                                )
                                .clickable { color = c },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (c == color) Text("✓", color = Color.White)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name, folderId, color, icon) },
                enabled = name.isNotBlank(),
            ) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (list != null) {
                    TextButton(onClick = onDelete) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

/* ---------------- 任务列表 ---------------- */

@Composable
internal fun TaskListContent(
    state: MainUiState,
    modifier: Modifier = Modifier,
    selectedTaskId: String? = null,
    onToggleComplete: (TaskEntity) -> Unit,
    onToggleImportant: (TaskEntity) -> Unit,
    onAddToMyDay: (TaskEntity) -> Unit,
    onRestore: (TaskEntity) -> Unit,
    onPermanentDelete: (TaskEntity) -> Unit,
    onOpenTask: (String) -> Unit,
    onCreateAt: (String, String?, String?) -> Unit,
) {
    // 日历视图（月/周，提案功能对齐 Web 端）
    if (state.filter.filter == TaskFilter.CALENDAR) {
        CalendarContent(
            tasks = state.tasks,
            lists = state.lists,
            onOpenTask = onOpenTask,
            onCreateAt = onCreateAt,
        )
        return
    }
    // 我的一天：建议区
    if (state.filter.filter == TaskFilter.MY_DAY && state.suggestions.isNotEmpty()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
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
                                color = if (DateUtils.isOverdue(task.dueDate)) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        TextButton(onClick = { onAddToMyDay(task) }) { Text("＋ 加入") }
                    }
                }
            }
        }
    }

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
                        TaskFilter.TRASH -> "🗑"
                        TaskFilter.SEARCH -> "🔍"
                        else -> "📋"
                    },
                    style = MaterialTheme.typography.displayLarge,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    when (state.filter.filter) {
                        TaskFilter.TRASH -> "回收站是空的"
                        TaskFilter.SEARCH -> "没有找到相关任务"
                        else -> "暂无任务，点击右下角添加"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    // 宽屏下按可用宽度自动分列（窄屏 1 列，宽屏 2–3 列）
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = AdaptiveLayoutPolicy.columnsFor(maxWidth.value)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            gridItems(tasks, key = { it.id }) { task ->
                TaskRow(
                    task = task,
                    inTrash = state.filter.filter == TaskFilter.TRASH,
                    selected = task.id == selectedTaskId,
                    onToggleComplete = { onToggleComplete(task) },
                    onToggleImportant = { onToggleImportant(task) },
                    onRestore = { onRestore(task) },
                    onPermanentDelete = { onPermanentDelete(task) },
                    onClick = {
                        if (state.filter.filter != TaskFilter.TRASH) onOpenTask(task.id)
                    },
                )
            }
        }
    }
}

@Composable
internal fun TaskRow(
    task: TaskEntity,
    inTrash: Boolean,
    selected: Boolean = false,
    onToggleComplete: () -> Unit,
    onToggleImportant: () -> Unit,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                             else MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = if (selected) androidx.compose.foundation.BorderStroke(
            1.5.dp,
            MaterialTheme.colorScheme.primary,
        ) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (inTrash) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(20.dp),
                )
            } else {
                IconButton(onClick = onToggleComplete, modifier = Modifier.size(30.dp)) {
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
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                    color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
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
            if (inTrash) {
                TextButton(onClick = onRestore) { Text("恢复") }
                TextButton(onClick = onPermanentDelete) {
                    Text("彻底删除", color = MaterialTheme.colorScheme.error)
                }
            } else if (task.important) {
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
        val timeText = task.dueTime?.let { it + (task.dueEndTime?.let { e -> "–$e" } ?: "") }.orEmpty()
        chips += ("📅 " + DateUtils.formatDue(task.dueDate, today) + timeText) to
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

/* ---------------- 新建任务对话框（支持智能语法 + 日历预填） ---------------- */

/** 日历点选新建的预填信息 */
data class TaskPrefill(
    val date: String,
    val time: String? = null,
    val endTime: String? = null,
)

@Composable
private fun AddTaskDialog(
    initialListId: String?,
    lists: List<ListEntity>,
    prefill: TaskPrefill?,
    smartCreate: (String, String?) -> Unit,
    plainCreate: (String, String?, String?, String?, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var listId by remember { mutableStateOf(initialListId) }
    val hasSyntax = remember(input) {
        Regex("[!！]|今天|明天|后天|周[一二三四五六日天]|星期[一二三四五六日天]|每周|每月|每年|我的一天|#|\\d+\\s*[点:：]")
            .containsMatchIn(input)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加任务") },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("任务标题") },
                    placeholder = { Text("如：明天下午3点开会 #工作 !") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasSyntax) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "✨ 检测到智能语法，将自动识别日期/提醒/重复/清单/星标",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                prefill?.let { p ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "将创建到：${formatPrefill(p)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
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
                                Text("${list.icon ?: "📄"} ${list.name}")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (input.isNotBlank()) {
                        if (hasSyntax) {
                            smartCreate(input, listId)
                        } else {
                            plainCreate(input.trim(), listId, prefill?.date, prefill?.time, prefill?.endTime)
                        }
                    }
                    onDismiss()
                },
                enabled = input.isNotBlank(),
            ) { Text("添加") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 预填展示："将创建到：11月21日（周五） 15:00–16:00" */
private fun formatPrefill(p: TaskPrefill): String {
    val date = runCatching { java.time.LocalDate.parse(p.date) }.getOrNull() ?: return p.date
    val week = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.CHINA)
    val sb = StringBuilder("${date.monthValue}月${date.dayOfMonth}日（周$week）")
    p.time?.let {
        sb.append(' ').append(it)
        p.endTime?.let { e -> sb.append('–').append(e) }
    }
    return sb.toString()
}
