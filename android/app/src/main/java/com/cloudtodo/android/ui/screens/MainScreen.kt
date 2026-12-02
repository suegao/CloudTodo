package com.cloudtodo.android.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.data.local.db.entity.FolderEntity
import com.cloudtodo.android.data.local.db.entity.ListEntity
import com.cloudtodo.android.data.local.db.entity.TagEntity
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.data.remote.dto.SmartParseDto
import com.cloudtodo.android.domain.model.FilterSpec
import com.cloudtodo.android.domain.model.SearchDateFilter
import com.cloudtodo.android.domain.model.TaskFilter
import com.cloudtodo.android.domain.model.TaskGrouper
import com.cloudtodo.android.domain.model.TaskPriority
import com.cloudtodo.android.domain.model.effectivePriority
import com.cloudtodo.android.domain.model.isHighPriority
import com.cloudtodo.android.ui.AppSection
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
    onOpenSettings: () -> Unit = {},
    onOpenFocus: () -> Unit = {},
    onOpenHabits: () -> Unit = {},
) {
    TaskListPane(
        state = state,
        viewModel = viewModel,
        onOpenTask = onOpenTask,
        onLogout = onLogout,
        onOpenSettings = onOpenSettings,
        onOpenFocus = onOpenFocus,
        onOpenHabits = onOpenHabits,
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
    onOpenSettings: () -> Unit = {},
    onOpenFocus: () -> Unit = {},
    onOpenHabits: () -> Unit = {},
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

    // Snackbar：软删除的消息带「撤销」动作（恢复任务）
    LaunchedEffect(state.addRequest) {
        if (state.addRequest > 0) {
            addPrefill = null
            showAddDialog = true
        }
    }

    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = if (state.undoDelete) "撤销" else null,
        )
        if (result == SnackbarResult.ActionPerformed && state.undoDelete) viewModel.undoDelete()
        viewModel.consumeMessage()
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
                    onCreateTag = { viewModel.createTag(it) },
                    onRenameTag = { id, name -> viewModel.renameTag(id, name) },
                    onDeleteTag = { id -> viewModel.deleteTag(id) },
                    onOpenSettings = onOpenSettings,
                    onOpenFocus = onOpenFocus,
                    onOpenHabits = onOpenHabits,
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
                            Text(filterTitle(state.filter, state.tags))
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
                                text = { Text("批量选择") },
                                onClick = {
                                    menuExpanded = false
                                    viewModel.enterSelectionMode()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("设置") },
                                onClick = {
                                    menuExpanded = false
                                    onOpenSettings()
                                },
                            )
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
                    // 底部已有快速输入栏，FAB 收敛为「完整选项」入口（清单 / 标签 / 日期 / 提醒）
                    FloatingActionButton(
                        onClick = {
                            addPrefill = null
                            showAddDialog = true
                        },
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "添加任务（完整选项）")
                    }
                }
            },
            bottomBar = {
                if (state.selectionMode) {
                    BatchBar(state = state, viewModel = viewModel)
                } else if (state.filter.filter != TaskFilter.TRASH) {
                    // 底部快速输入栏：回车即建（智能语法）；回收站视图不提供添加入口
                    QuickAddBar(
                        onCreate = { text -> viewModel.quickCreate(text) },
                        parse = viewModel::parseSmart,
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { padding ->
                // 下拉刷新同步（isRefreshing 与顶栏同步按钮共用同一状态）
                PullToRefreshBox(
                    isRefreshing = state.syncing,
                    onRefresh = { viewModel.syncNow() },
                    modifier = Modifier.padding(padding),
                ) {
                Column(modifier = Modifier.fillMaxSize()) {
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
                                placeholder = { Text("搜索标题与备注") },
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
                    if (state.filter.filter == TaskFilter.SEARCH) {
                        SearchFilterBar(state = state, viewModel = viewModel)
                    }
                    TaskListContent(
                        state = state,
                        modifier = Modifier,
                        selectedTaskId = selectedTaskId,
                        onToggleSelection = viewModel::toggleTaskSelection,
                        onMove = viewModel::moveTask,
                        onEmptyAdd = { addPrefill = null; showAddDialog = true },
                        onReschedule = viewModel::rescheduleTask,
                        onToggleComplete = { viewModel.setCompleted(it.id, !it.completed) },
                        onToggleImportant = { viewModel.setImportant(it.id, !it.important) },
                        onAddToMyDay = { viewModel.setMyDay(it.id, DateUtils.today()) },
                        onDelete = { viewModel.deleteTask(it.id) },
                        onRestore = { viewModel.restoreTask(it.id) },
                        onPermanentDelete = { viewModel.deleteTaskPermanent(it.id) },
                        onOpenTask = onOpenTask,
                        onCreateAt = { date, time, endTime ->
                            addPrefill = TaskPrefill(date, time, endTime)
                            showAddDialog = true
                        },
                    )
                }
                }   // PullToRefreshBox
            }
        }

    if (showAddDialog) {
        val isListView = state.filter.filter == TaskFilter.LIST
        AddTaskDialog(
            initialListId = if (isListView) state.filter.listId else null,
            lists = state.lists,
            tags = state.tags,
            initialTagIds = if (state.filter.filter == TaskFilter.TAG) {
                listOfNotNull(state.filter.tagId)
            } else {
                emptyList()
            },
            prefill = addPrefill,
            viewModel = viewModel,
            onCreate = { draft, steps, tagNames -> viewModel.createTask(draft, steps, tagNames) },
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
private fun filterTitle(spec: FilterSpec, tags: List<TagEntity> = emptyList()): String {
    if (spec.filter == TaskFilter.LIST) return "清单任务"
    if (spec.filter == TaskFilter.SEARCH) return "搜索: ${spec.keyword}"
    if (spec.filter == TaskFilter.TAG) {
        val name = tags.firstOrNull { it.id == spec.tagId }?.name ?: ""
        return "# $name"
    }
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
    onCreateTag: (String) -> Unit,
    onRenameTag: (String, String) -> Unit,
    onDeleteTag: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFocus: () -> Unit,
    onOpenHabits: () -> Unit,
    onLogout: () -> Unit,
) {
    var showFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showTagDialog by remember { mutableStateOf(false) }
    var newTagName by remember { mutableStateOf("") }
    var showTagManage by remember { mutableStateOf(false) }
    var renamingTag by remember { mutableStateOf<TagEntity?>(null) }
    var renamingTagName by remember { mutableStateOf("") }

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

        HorizontalDivider(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        NavigationDrawerItem(
            label = { Text("专注") },
            icon = { Text("⏱") },
            selected = state.section == AppSection.FOCUS,
            onClick = onOpenFocus,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        NavigationDrawerItem(
            label = { Text("习惯") },
            icon = { Text("✅") },
            selected = state.section == AppSection.HABITS,
            onClick = onOpenHabits,
            modifier = Modifier.padding(horizontal = 12.dp),
        )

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

        // 标签区（跨清单的用户级标签，一个任务可挂多个）
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "标签",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = { newTagName = ""; showTagDialog = true }) {
                Icon(Icons.Filled.Add, contentDescription = "新建标签")
            }
        }
        state.tags.forEach { tag ->
            val count = state.tagCounts[tag.id] ?: 0
            NavigationDrawerItem(
                label = { Text("# ${tag.name}") },
                icon = { Text("#") },
                badge = {
                    if (count > 0) {
                        Text(
                            count.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                selected = currentKey == "tag:${tag.id}",
                onClick = { onSelect(FilterSpec(TaskFilter.TAG, tagId = tag.id)) },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        if (state.tags.isEmpty()) {
            Text(
                "暂无标签，点击 + 新建",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
        if (state.tags.isNotEmpty()) {
            NavigationDrawerItem(
                label = { Text("管理标签") },
                icon = { Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                selected = false,
                onClick = { showTagManage = true },
                modifier = Modifier.padding(horizontal = 12.dp),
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
            label = { Text("设置") },
            icon = { Text("⚙") },
            selected = false,
            onClick = onOpenSettings,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        NavigationDrawerItem(
            label = { Text("退出登录") },
            icon = { Text("🚪") },
            selected = false,
            onClick = onLogout,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }

    // 新建标签
    if (showTagDialog) {
        AlertDialog(
            onDismissRequest = { showTagDialog = false },
            title = { Text("新建标签") },
            text = {
                OutlinedTextField(
                    value = newTagName,
                    onValueChange = { newTagName = it },
                    singleLine = true,
                    label = { Text("标签名称") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateTag(newTagName)
                    showTagDialog = false
                }) { Text("创建") }
            },
            dismissButton = {
                TextButton(onClick = { showTagDialog = false }) { Text("取消") }
            },
        )
    }

    // 管理标签（重命名 / 删除）
    if (showTagManage) {
        AlertDialog(
            onDismissRequest = { showTagManage = false },
            title = { Text("管理标签") },
            text = {
                Column {
                    if (state.tags.isEmpty()) {
                        Text("还没有标签", style = MaterialTheme.typography.bodyMedium)
                    }
                    state.tags.forEach { tag ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("# ${tag.name}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = {
                                renamingTag = tag
                                renamingTagName = tag.name
                            }) {
                                Icon(Icons.Filled.Edit, contentDescription = "重命名", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteTag(tag.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "删除", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTagManage = false }) { Text("完成") }
            },
        )
    }

    // 重命名标签
    renamingTag?.let { tag ->
        AlertDialog(
            onDismissRequest = { renamingTag = null },
            title = { Text("重命名标签") },
            text = {
                OutlinedTextField(
                    value = renamingTagName,
                    onValueChange = { renamingTagName = it },
                    singleLine = true,
                    label = { Text("标签名称") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameTag(tag.id, renamingTagName)
                    renamingTag = null
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { renamingTag = null }) { Text("取消") }
            },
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
    onDelete: (TaskEntity) -> Unit,
    onRestore: (TaskEntity) -> Unit,
    onPermanentDelete: (TaskEntity) -> Unit,
    onOpenTask: (String) -> Unit,
    onCreateAt: (String, String?, String?) -> Unit,
    onToggleSelection: (String) -> Unit = {},
    onMove: (String, Boolean) -> Unit = { _, _ -> },
    onEmptyAdd: () -> Unit = {},
    onReschedule: (String, String?) -> Unit = { _, _ -> },
) {
    // 日历视图（月/周，提案功能对齐 Web 端）
    if (state.filter.filter == TaskFilter.CALENDAR) {
        CalendarContent(
            tasks = state.tasks,
            lists = state.lists,
            onOpenTask = onOpenTask,
            onCreateAt = onCreateAt,
            onReschedule = onReschedule,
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
                        TaskFilter.SEARCH -> "没有找到相关任务，试试调整关键词或筛选"
                        TaskFilter.COMPLETED -> "还没有已完成的任务"
                        TaskFilter.IMPORTANT -> "还没有重要任务"
                        TaskFilter.MY_DAY -> "今天还没有任务，添加一件小事开始吧"
                        TaskFilter.TAG -> "这个标签还没有任务，点击添加"
                        else -> "暂无任务，点击添加开始记录"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.filter.filter != TaskFilter.TRASH) {
                    TextButton(onClick = onEmptyAdd) { Text("＋ 添加任务") }
                }
            }
        }
        return
    }
    // 标准列表详情使用单列；分组由纯函数保证顺序。
    val groups = TaskGrouper.group(tasks, state.filter.filter)
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(1),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            groups.forEach { group ->
                item(key = "header-${group.label}", span = { GridItemSpan(maxCurrentLineSpan) }) {
                    GroupHeader("${group.label} (${group.tasks.size})")
                }
                items(group.tasks.size) { index ->
                    val task = group.tasks[index]
                    TaskRow(
                        task = task,
                        inTrash = state.filter.filter == TaskFilter.TRASH,
                        tags = state.tags,
                        lists = state.lists,
                        selected = task.id == selectedTaskId,
                        selectionMode = state.selectionMode,
                        batchSelected = task.id in state.selectedTaskIds,
                        manualSort = state.sortMode == SortMode.MANUAL,
                        onToggleSelection = { onToggleSelection(task.id) },
                        onMoveUp = { onMove(task.id, true) },
                        onMoveDown = { onMove(task.id, false) },
                        onToggleComplete = { onToggleComplete(task) },
                        onToggleImportant = { onToggleImportant(task) },
                        onDelete = { onDelete(task) },
                        onRestore = { onRestore(task) },
                        onPermanentDelete = { onPermanentDelete(task) },
                        onClick = {
                            if (state.selectionMode) onToggleSelection(task.id)
                            else if (state.filter.filter != TaskFilter.TRASH) onOpenTask(task.id)
                        },
                    )
                }
            }
        }
    }
}

/** 列表分组头（已完成收纳；宽屏「我的一天」面板复用） */
@Composable
internal fun GroupHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp, bottom = 2.dp),
    )
}

/**
 * 任务行。移动端交互（对齐 docs/prototype/android 原型）：
 * - 左右滑动（SwipeToDismissBox）：右滑完成（回收站内为恢复），左滑删除（回收站内为彻底删除）；
 *   滑动露出方向色块与图标，过阈值执行后行自行消失（列表过滤）或保持（完成/恢复）。
 * - 完成切换带触觉反馈；选中态 / 勾选态有过渡动画；触控目标 ≥ 44dp。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskRow(
    task: TaskEntity,
    inTrash: Boolean,
    tags: List<TagEntity> = emptyList(),
    lists: List<ListEntity> = emptyList(),
    selected: Boolean = false,
    selectionMode: Boolean = false,
    batchSelected: Boolean = false,
    manualSort: Boolean = false,
    onToggleSelection: () -> Unit = {},
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {},
    onToggleComplete: () -> Unit,
    onToggleImportant: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                // 右滑：完成 / 恢复（列表随之刷新，行回到原位由过滤逻辑决定）
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (inTrash) onRestore() else onToggleComplete()
                    false
                }
                // 左滑：删除 / 彻底删除
                SwipeToDismissBoxValue.EndToStart -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (inTrash) onPermanentDelete() else onDelete()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier.fillMaxWidth(),
        // 抽屉打开等场景禁用手势的意义不大，两个方向都启用
        enableDismissFromStartToEnd = !selectionMode,
        enableDismissFromEndToStart = !selectionMode,
        backgroundContent = {
            SwipeBackground(
                direction = dismissState.dismissDirection,
                inTrash = inTrash,
            )
        },
    ) {
        val containerColor by animateColorAsState(
            targetValue = if (selected || batchSelected) MaterialTheme.colorScheme.primaryContainer
                          else MaterialTheme.colorScheme.surface,
            label = "taskRowContainer",
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = containerColor),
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
                if (selectionMode) {
                    IconButton(onClick = onToggleSelection, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = if (batchSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                            contentDescription = if (batchSelected) "取消选择" else "选择任务",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else if (inTrash) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .size(24.dp),
                    )
                } else {
                    // 触控目标 44dp（图标 24dp），完成时触觉反馈 + 图标缩放动画
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleComplete()
                        },
                        modifier = Modifier.size(44.dp),
                    ) {
                        val scale by animateFloatAsState(
                            targetValue = if (task.completed) 1f else 0.92f,
                            label = "checkScale",
                        )
                        Icon(
                            imageVector = if (task.completed) Icons.Outlined.CheckCircle else Icons.Outlined.Circle,
                            contentDescription = if (task.completed) "已完成" else "未完成",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size((24 * scale).dp),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                        color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurface,
                    )
                    val chips = buildTaskChips(task, tags, lists)
                    if (chips.isNotEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            chips.forEach { (text, color) ->
                                item {
                                    Text(
                                        text = text,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = color,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
                if (inTrash) {
                    TextButton(onClick = onRestore) { Text("恢复") }
                    TextButton(onClick = onPermanentDelete) {
                        Text("彻底删除", color = MaterialTheme.colorScheme.error)
                    }
                } else if (manualSort) {
                    IconButton(onClick = onMoveUp, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "上移", modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onMoveDown, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.ArrowDownward, contentDescription = "下移", modifier = Modifier.size(16.dp))
                    }
                } else if (task.isHighPriority) {
                    Text("★", color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
    }
}

/** 滑动露出的操作背景：右滑完成=主色（回收站为恢复）、左滑删除=error 色 */
@Composable
private fun SwipeBackground(
    direction: SwipeToDismissBoxValue,
    inTrash: Boolean,
) {
    val startToEnd = direction == SwipeToDismissBoxValue.StartToEnd
    val endToStart = direction == SwipeToDismissBoxValue.EndToStart
    val color = when {
        startToEnd -> if (inTrash) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
        endToStart -> MaterialTheme.colorScheme.error
        else -> Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(color, MaterialTheme.shapes.medium)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (startToEnd) Arrangement.Start else Arrangement.End,
    ) {
        if (startToEnd || endToStart) {
            Icon(
                imageVector = if (startToEnd) {
                    if (inTrash) Icons.Filled.Sync else Icons.Outlined.CheckCircle
                } else {
                    Icons.Filled.Delete
                },
                contentDescription = if (startToEnd) {
                    if (inTrash) "恢复" else "完成"
                } else if (inTrash) "彻底删除" else "删除",
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * 底部快速输入栏（移动端快速捕获，对齐原型）：回车 / 点发送即建（智能语法解析）。
 * 完整字段（清单 / 标签 / 日期 / 提醒）仍走 FAB 唤起的「添加任务」弹窗。
 */
@Composable
private fun QuickAddBar(
    onCreate: (String) -> Unit,
    parse: (String, (SmartParseDto) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember { mutableStateOf("") }
    var parsed by remember { mutableStateOf(SmartParseDto()) }
    var parsedInput by remember { mutableStateOf("") }
    LaunchedEffect(text) {
        if (text.isBlank()) {
            parsed = SmartParseDto()
            parsedInput = text
            return@LaunchedEffect
        }
        parsed = com.cloudtodo.android.util.SmartParser.parse(text)
        parsedInput = text
        kotlinx.coroutines.delay(250)
        parse(text) { result -> if (result.title.isNotBlank() || result.tokens.isNotEmpty()) parsed = result }
    }
    val submit = {
        val raw = text.trim()
        if (raw.isNotEmpty()) {
            // 点击芯片时已从输入文本移除对应语法；保留其余 tokens 让仓库解析日期/标签等字段。
            onCreate(raw)
            text = ""
        }
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            val active = if (parsedInput == text) parsed else com.cloudtodo.android.util.SmartParser.parse(text)
            if (active.tokens.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    items(active.tokens) { token ->
                        FilterChip(
                            selected = true,
                            onClick = {
                                val from = text.indexOf(token.raw)
                                if (from >= 0) text = text.removeRange(from, from + token.raw.length)
                            },
                            label = { Text("${token.label ?: token.raw} ×", maxLines = 1) },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("添加任务，如：明天3点 #工作", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = CircleShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(onClick = { submit() }, enabled = text.isNotBlank()) {
                    Icon(Icons.Filled.Add, contentDescription = "添加")
                }
            }
        }
    }
}

@Composable
private fun buildTaskChips(task: TaskEntity, tags: List<TagEntity> = emptyList(), lists: List<ListEntity> = emptyList()): List<Pair<String, Color>> {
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
    val list = lists.firstOrNull { it.id == task.listId }
    chips += ("${list?.icon ?: "📄"} ${list?.name ?: "未归类"}") to MaterialTheme.colorScheme.onSurfaceVariant
    task.tagIds.forEach { gid ->
        val tag = tags.firstOrNull { it.id == gid }
        if (tag != null) chips += "# ${tag.name}" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    if (task.effectivePriority != TaskPriority.NONE) {
        chips += "★ ${task.effectivePriority.label}优先级" to
            if (task.isHighPriority) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
    }
    if (!task.reminderAt.isNullOrBlank()) {
        chips += "⏰ ${DateUtils.formatReminderTime(task.reminderAt)}" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    if (task.repeatType != "NONE") {
        chips += "🔁 ${repeatLabel(task.repeatType, task.repeatWeekdays)}" to MaterialTheme.colorScheme.onSurfaceVariant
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
