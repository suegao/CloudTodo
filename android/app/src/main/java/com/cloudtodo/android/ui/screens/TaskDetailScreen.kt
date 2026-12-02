package com.cloudtodo.android.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.cloudtodo.android.data.local.db.entity.AttachmentEntity
import com.cloudtodo.android.data.local.db.entity.ListEntity
import com.cloudtodo.android.data.local.db.entity.StepEntity
import com.cloudtodo.android.data.local.db.entity.TagEntity
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.domain.model.TaskPriority
import com.cloudtodo.android.domain.model.effectivePriority
import com.cloudtodo.android.domain.model.isHighPriority
import com.cloudtodo.android.ui.MainViewModel
import com.cloudtodo.android.util.DateUtils
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 任务详情页（紧凑屏入口）：任务不存在时自动返回。
 */
@Composable
fun TaskDetailScreen(
    task: TaskEntity?,
    steps: List<StepEntity>,
    attachments: List<AttachmentEntity>,
    lists: List<ListEntity>,
    tags: List<TagEntity>,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onStartFocus: (String) -> Unit = {},
) {
    if (task == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    TaskDetailPane(
        task = task,
        steps = steps,
        attachments = attachments,
        lists = lists,
        tags = tags,
        viewModel = viewModel,
        showBackButton = true,
        onBack = onBack,
        onStartFocus = onStartFocus,
    )
}

/**
 * 任务详情面板。宽屏（折叠屏展开 / 平板）下作为右栏复用，见 ui/adaptive/AdaptiveHome.kt。
 *
 * 与 [TaskDetailScreen] 的差异：
 * - 任务为 null 时渲染空状态而不是返回（双栏模式下右侧需要常驻）。
 * - 顶栏可隐藏返回箭头（双栏模式由左栏承担导航），改为「收起」按钮取消选中，
 *   右栏回到「我的一天」面板（onCollapse 非空时展示）。
 * - 内容最大宽度 640dp，避免超宽屏下文字被拉伸。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailPane(
    task: TaskEntity?,
    steps: List<StepEntity>,
    attachments: List<AttachmentEntity>,
    lists: List<ListEntity>,
    tags: List<TagEntity>,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    topBarWindowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    showBackButton: Boolean = true,
    onBack: () -> Unit = {},
    /** 宽屏取消选中（收起详情回「我的一天」面板）；null = 不展示收起按钮 */
    onCollapse: (() -> Unit)? = null,
    /** 从任务详情开始专注；null = 不展示入口 */
    onStartFocus: ((String) -> Unit)? = null,
) {
    if (task == null) {
        EmptyDetailPane(modifier)
        return
    }

    var title by remember(task.id, task.title) { mutableStateOf(task.title) }
    var notes by remember(task.id, task.notes) { mutableStateOf(task.notes ?: "") }
    var newStep by remember(task.id) { mutableStateOf("") }
    var showDeleteDialog by remember(task.id) { mutableStateOf(false) }
    var showDatePicker by remember(task.id) { mutableStateOf(false) }
    /** 提醒的日期选择（与截止日期解耦：先选日期再选时刻） */
    var showReminderDatePicker by remember(task.id) { mutableStateOf(false) }
    var showTimePicker by remember(task.id) { mutableStateOf(false) }
    /** 任务时间 / 结束时间选择（提案：对齐 Web 端起止时间字段） */
    var showDueTimePicker by remember(task.id) { mutableStateOf(false) }
    var showDueEndTimePicker by remember(task.id) { mutableStateOf(false) }
    var showListMenu by remember(task.id) { mutableStateOf(false) }
    var showRepeatMenu by remember(task.id) { mutableStateOf(false) }
    var showRepeatDialog by remember(task.id) { mutableStateOf(false) }
    var showTagMenu by remember(task.id) { mutableStateOf(false) }
    var pendingReminderDate by remember(task.id) { mutableStateOf<LocalDate?>(null) }
    // flatMapLatest 切换任务时可能仍持有上一条列表值，按 taskId 过滤避免短暂串任务。
    val taskSteps = remember(steps, task.id) { steps.filter { it.taskId == task.id } }
    val taskAttachments = remember(attachments, task.id) { attachments.filter { it.taskId == task.id } }
    val context = androidx.compose.ui.platform.LocalContext.current

    // 附件下载完成后用 FileProvider 打开
    LaunchedEffect(task.id) {
        viewModel.downloadEvents.collect { file ->
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "*/*")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) viewModel.uploadAttachment(task.id, uri)
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = contentWindowInsets,
        topBar = {
            TopAppBar(
                windowInsets = topBarWindowInsets,
                title = { Text("任务详情", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    } else if (onCollapse != null) {
                        // 宽屏：收起详情，右栏回到「我的一天」面板
                        IconButton(onClick = onCollapse) {
                            Icon(Icons.Filled.Close, contentDescription = "收起")
                        }
                    }
                },
                actions = {
                    if (onStartFocus != null) {
                        TextButton(onClick = { onStartFocus(task.id) }) { Text("▶ 专注") }
                    }
                    TextButton(onClick = { viewModel.setImportant(task.id, !task.isHighPriority) }) {
                        Text(if (task.isHighPriority) "★ 已标星" else "☆ 标星")
                    }
                },
            )
        },
    ) { padding ->
        // 宽屏下限制内容最大宽度，避免文字被拉伸；窄屏下与原来一致
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (it.isNotBlank()) viewModel.setTitle(task.id, it)
                    },
                    label = { Text("任务标题") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.setCompleted(task.id, !task.completed) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (task.completed) "↩ 重新打开" else "✓ 标记完成")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.setMyDay(task.id, if (task.myDayDate.isNullOrBlank()) DateUtils.today() else null)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            if (!task.myDayDate.isNullOrBlank() && task.myDayDate!! <= DateUtils.today()) "☀ 我的一天" else "＋ 我的一天"
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))

                DetailRow(label = "所属清单") {
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showListMenu = true }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(lists.find { it.id == task.listId }?.name ?: "未归类")
                            Text("▾", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = showListMenu, onDismissRequest = { showListMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("未归类") },
                                onClick = {
                                    viewModel.setList(task.id, null)
                                    showListMenu = false
                                },
                            )
                            lists.forEach { list ->
                                DropdownMenuItem(
                                    text = { Text(list.name) },
                                    onClick = {
                                        viewModel.setList(task.id, list.id)
                                        showListMenu = false
                                    },
                                )
                            }
                        }
                    }
                }

                DetailRow(label = "优先级") {
                    PrioritySelector(selected = task.effectivePriority, onSelect = { viewModel.setPriority(task.id, it) })
                }

                DetailRow(label = "标签") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // 已挂标签：chip + × 移除
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            task.tagIds.forEach { gid ->
                                val tag = tags.firstOrNull { it.id == gid }
                                if (tag != null) {
                                    Row(
                                        modifier = Modifier
                                            .background(
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                RoundedCornerShape(12.dp),
                                            )
                                            .padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "# ${tag.name}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        IconButton(
                                            onClick = {
                                                viewModel.setTaskTags(
                                                    task.id,
                                                    task.tagIds - gid,
                                                )
                                            },
                                            modifier = Modifier.size(20.dp),
                                        ) {
                                            Icon(
                                                Icons.Filled.Clear,
                                                contentDescription = "移除标签",
                                                modifier = Modifier.size(12.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showTagMenu = true }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                if (task.tagIds.isEmpty()) "添加标签" else "编辑标签",
                                color = if (task.tagIds.isEmpty()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            Text("▾", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = showTagMenu, onDismissRequest = { showTagMenu = false }) {
                            tags.forEach { tag ->
                                val on = task.tagIds.contains(tag.id)
                                DropdownMenuItem(
                                    text = { Text("# ${tag.name}") },
                                    trailingIcon = {
                                        if (on) {
                                            Icon(Icons.Filled.Check, contentDescription = "已选中")
                                        }
                                    },
                                    onClick = {
                                        val next = if (on) {
                                            task.tagIds - tag.id
                                        } else {
                                            task.tagIds + tag.id
                                        }
                                        viewModel.setTaskTags(task.id, next)
                                        showTagMenu = false
                                    },
                                )
                            }
                            if (tags.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("还没有标签，先在抽屉里新建") },
                                    onClick = { showTagMenu = false },
                                )
                            }
                        }
                    }
                }

                DetailRow(label = "截止日期") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDatePicker = true }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (task.dueDate.isNullOrBlank()) "未设置" else DateUtils.formatDue(task.dueDate),
                            color = if (task.dueDate.isNullOrBlank()) MaterialTheme.colorScheme.onSurfaceVariant
                            else if (DateUtils.isOverdue(task.dueDate!!)) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        Row {
                            if (!task.dueDate.isNullOrBlank()) {
                                // 清除截止日期同时清空任务起止时间（与 Web 端一致）
                                TextButton(onClick = {
                                    viewModel.setDueDate(task.id, null)
                                    viewModel.setDueTime(task.id, null)
                                    viewModel.setDueEndTime(task.id, null)
                                }) { Text("清除") }
                            }
                            Text("📅")
                        }
                    }
                }

                DetailRow(label = "任务时间") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDueTimePicker = true }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = task.dueTime ?: "未设置",
                            color = if (task.dueTime.isNullOrBlank()) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        Row {
                            if (!task.dueTime.isNullOrBlank()) {
                                TextButton(onClick = { viewModel.setDueTime(task.id, null) }) { Text("清除") }
                            }
                            Text("🕐")
                        }
                    }
                }

                DetailRow(label = "结束时间") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDueEndTimePicker = true }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = task.dueEndTime ?: "未设置",
                            color = if (task.dueEndTime.isNullOrBlank()) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        Row {
                            if (!task.dueEndTime.isNullOrBlank()) {
                                TextButton(onClick = { viewModel.setDueEndTime(task.id, null) }) { Text("清除") }
                            }
                            Text("🕔")
                        }
                    }
                }

                DetailRow(label = "提醒时间") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showReminderDatePicker = true }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (task.reminderAt.isNullOrBlank()) "未设置" else
                                "${DateUtils.formatDue(task.reminderAt.take(10))} ${DateUtils.formatReminderTime(task.reminderAt)}",
                            color = if (task.reminderAt.isNullOrBlank()) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        Row {
                            if (!task.reminderAt.isNullOrBlank()) {
                                TextButton(onClick = { viewModel.setReminder(task.id, null) }) { Text("清除") }
                            }
                            Text("⏰")
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = false, onClick = { viewModel.setReminder(task.id, "${task.dueDate ?: DateUtils.today()}T${task.dueTime ?: "09:00"}") }, label = { Text("任务时间") })
                        FilterChip(selected = false, onClick = { viewModel.setReminder(task.id, "${task.dueDate ?: DateUtils.today()}T09:00") }, label = { Text("当天 09:00") })
                        FilterChip(selected = false, onClick = { viewModel.setReminder(task.id, "${DateUtils.plusDays(DateUtils.today(), 1)}T09:00") }, label = { Text("明天 09:00") })
                        FilterChip(selected = false, onClick = { viewModel.setReminder(task.id, DateUtils.reminderAfterMinutes(60)) }, label = { Text("1 小时后") })
                    }
                }

                DetailRow(label = "重复") {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showRepeatMenu = true }.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(repeatLabel(task.repeatType, task.repeatWeekdays))
                            val detail = buildList {
                                task.repeatWeekdays?.takeIf { it.isNotBlank() }?.let { add("星期 ${it.replace(',', '、')}") }
                                task.repeatDayOfMonth?.let { add("每月 $it 日") }
                                task.repeatUntil?.let { add("截至 $it") }
                                task.repeatCount?.let { add("共 $it 次") }
                                task.repeatOccurrence?.let { add("第 $it 次") }
                            }.joinToString(" · ")
                            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { showRepeatDialog = true }) { Text("自定义") }
                        Text("▾", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DropdownMenu(expanded = showRepeatMenu, onDismissRequest = { showRepeatMenu = false }) {
                        REPEAT_OPTIONS.forEach { (value, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    viewModel.setRepeat(task.id, value, 1)
                                    showRepeatMenu = false
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))

                Text("备注", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = notes,
                    onValueChange = {
                        notes = it
                        viewModel.setNotes(task.id, it)
                    },
                    placeholder = { Text("添加备注…") },
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                )

                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))

                Text("步骤", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                taskSteps.forEach { step ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = step.completed,
                            onCheckedChange = { viewModel.setStepCompleted(step.id, it) },
                        )
                        Text(
                            text = step.title,
                            modifier = Modifier.weight(1f),
                            textDecoration = if (step.completed) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                            color = if (step.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        IconButton(onClick = { viewModel.deleteStep(step.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "删除步骤",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newStep,
                        onValueChange = { newStep = it },
                        placeholder = { Text("添加步骤") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            if (newStep.isNotBlank()) {
                                viewModel.addStep(task.id, newStep)
                                newStep = ""
                            }
                        },
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "添加")
                    }
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("附件", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { filePicker.launch("*/*") }) {
                        Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("上传")
                    }
                }
                taskAttachments.forEach { att ->
                    AttachmentRow(
                        attachment = att,
                        onDownload = { viewModel.downloadAttachment(att.id) },
                        onDelete = { viewModel.deleteAttachment(att.id) },
                    )
                }

                Spacer(Modifier.height(24.dp))
                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(4.dp))
                    Text("删除任务", color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "创建于 ${task.createdAt?.take(10) ?: "-"} · 更新于 ${task.updatedAt?.take(16)?.replace('T', ' ') ?: "-"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    /* ---------- 提醒日期选择（选完继续选时刻） ---------- */
    if (showReminderDatePicker) {
        val initialMillis: Long? = (task.reminderAt ?: task.dueDate)?.let {
            runCatching { LocalDate.parse(it.take(10)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showReminderDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = datePickerState.selectedDateMillis
                    if (millis != null) {
                        pendingReminderDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        showTimePicker = true
                    }
                    showReminderDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showReminderDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    /* ---------- 截止日期选择 ---------- */
    if (showDatePicker) {
        val initialMillis: Long? = task.dueDate?.let {
            runCatching { LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = datePickerState.selectedDateMillis
                    if (millis != null) {
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        // 提醒与截止日期解耦（对齐 Web 端）：只设日期，不串联提醒时间
                        viewModel.setDueDate(task.id, date.toString())
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    /* ---------- 提醒时间选择（先选日期再选时刻） ---------- */
    if (showTimePicker) {
        TimePickerDialog(
            title = "提醒时间",
            initialHour = task.reminderAt?.let { runCatching { it.substring(11, 13).toInt() }.getOrNull() } ?: 9,
            initialMinute = task.reminderAt?.let { runCatching { it.substring(14, 16).toInt() }.getOrNull() } ?: 0,
            onOk = { hour, minute ->
                val date = pendingReminderDate ?: LocalDate.parse(task.dueDate ?: DateUtils.today())
                viewModel.setReminder(task.id, String.format("%sT%02d:%02d", date, hour, minute))
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }

    /* ---------- 任务时间 / 结束时间选择（提案：起止时间字段） ---------- */
    if (showDueTimePicker) {
        TimePickerDialog(
            title = "任务时间",
            initialHour = task.dueTime?.let { runCatching { it.substring(0, 2).toInt() }.getOrNull() } ?: 9,
            initialMinute = task.dueTime?.let { runCatching { it.substring(3, 5).toInt() }.getOrNull() } ?: 0,
            onOk = { hour, minute ->
                viewModel.setDueTime(task.id, String.format("%02d:%02d", hour, minute))
                showDueTimePicker = false
            },
            onDismiss = { showDueTimePicker = false },
        )
    }
    if (showDueEndTimePicker) {
        TimePickerDialog(
            title = "结束时间",
            initialHour = task.dueEndTime?.let { runCatching { it.substring(0, 2).toInt() }.getOrNull() }
                ?: task.dueTime?.let { runCatching { it.substring(0, 2).toInt() }.getOrNull() }?.plus(1) ?: 10,
            initialMinute = task.dueEndTime?.let { runCatching { it.substring(3, 5).toInt() }.getOrNull() } ?: 0,
            onOk = { hour, minute ->
                viewModel.setDueEndTime(task.id, String.format("%02d:%02d", hour, minute))
                showDueEndTimePicker = false
            },
            onDismiss = { showDueEndTimePicker = false },
        )
    }

    if (showRepeatDialog) {
        RepeatRuleDialog(
            initialType = task.repeatType,
            initialInterval = task.repeatInterval,
            initialWeekdays = task.repeatWeekdays,
            initialDayOfMonth = task.repeatDayOfMonth,
            initialUntil = task.repeatUntil,
            initialCount = task.repeatCount,
            onDismiss = { showRepeatDialog = false },
            onConfirm = { type, interval, days, day, until, count ->
                viewModel.setRepeatRule(task.id, type, interval, days, day, until, count)
                showRepeatDialog = false
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("删除任务") },
            text = { Text("确定删除这个任务吗？删除会同步到其他设备。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteTask(task.id)
                    showDeleteDialog = false
                    onBack()
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun DetailRow(label: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

/** 时间选择对话框（24 小时制，供提醒/任务时间/结束时间共用） */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onOk: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = timePickerState) },
        confirmButton = {
            TextButton(onClick = { onOk(timePickerState.hour, timePickerState.minute) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun AttachmentRow(
    attachment: AttachmentEntity,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("📎")
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(attachment.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(
                DateUtils.formatFileSize(attachment.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onDownload) { Text("下载") }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = "删除附件",
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 双栏模式下右侧详情栏的空状态（尚未选中任务）。
 */
@Composable
fun EmptyDetailPane(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("📋", style = MaterialTheme.typography.displayLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                "从左侧列表选择一个任务查看详情",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
