package com.cloudtodo.android.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudtodo.android.data.local.db.entity.ListEntity
import com.cloudtodo.android.data.local.db.entity.TaskEntity
import com.cloudtodo.android.domain.model.isHighPriority
import com.cloudtodo.android.util.DateUtils
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** 周视图小时槽节距（对齐原型 WEEK_ROW_H = 26dp） */
private val WEEK_SLOT_DP = 26.dp
private const val WEEK_SLOTS = 24

/**
 * 日历视图（月 / 周双视图）：对齐 Web 端日历。
 * 移动端交互约定：点击日期/时段 → 新建（预填起止时间）；点击事件块 → 打开详情。
 * 不做拖选创建 / 拖拽改期（触屏成本高，待确认后再加）。
 *
 * @param tasks 全部有截止日期的任务（含已完成，由 Repository 的 CALENDAR 过滤给出）
 * @param lists 清单列表（事件块左侧色条取清单主题色）
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CalendarContent(
    tasks: List<TaskEntity>,
    lists: List<ListEntity>,
    onOpenTask: (String) -> Unit,
    onCreateAt: (date: String, time: String?, endTime: String?) -> Unit,
    onReschedule: (taskId: String, date: String?) -> Unit,
) {
    var viewMode by remember { mutableStateOf("month") } // month | week | day | agenda
    var anchor by remember { mutableStateOf(LocalDate.now()) }
    var rescheduleTask by remember { mutableStateOf<TaskEntity?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        CalendarToolbar(
            title = calendarTitle(anchor, viewMode),
            viewMode = viewMode,
            onViewMode = { viewMode = it },
            onPrev = { anchor = shift(anchor, viewMode, -1) },
            onNext = { anchor = shift(anchor, viewMode, 1) },
            onToday = { anchor = LocalDate.now() },
        )
        when (viewMode) {
            "week" -> WeekGrid(tasks, lists, anchor, onOpenTask, onCreateAt)
            "day" -> DayView(tasks, lists, anchor, onOpenTask, onCreateAt) { rescheduleTask = it }
            "agenda" -> AgendaView(tasks, anchor, onOpenTask, onCreateAt) { rescheduleTask = it }
            else -> MonthGrid(tasks, lists, anchor, onOpenTask, onCreateAt)
        }
    }

    rescheduleTask?.let { task ->
        val initial = task.dueDate?.let { runCatching { LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull() }
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { rescheduleTask = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onReschedule(task.id, Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                    rescheduleTask = null
                }) { Text("改期") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { onReschedule(task.id, null); rescheduleTask = null }) { Text("取消计划日期") }
                    TextButton(onClick = { rescheduleTask = null }) { Text("取消") }
                }
            },
        ) {
            DatePicker(state = state, title = { Text("改期到", Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

@Composable
private fun CalendarToolbar(
    title: String,
    viewMode: String,
    onViewMode: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // 月/周/日/议程分段切换
        Surface(
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row {
                listOf("month" to "月", "week" to "周", "day" to "日", "agenda" to "议程").forEach { (key, label) ->
                    Text(
                        label,
                        fontSize = 12.sp,
                        fontWeight = if (viewMode == key) FontWeight.Bold else FontWeight.Normal,
                        color = if (viewMode == key) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .clickable { onViewMode(key) }
                            .background(
                                if (viewMode == key) MaterialTheme.colorScheme.primary else Color.Transparent,
                            )
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        TextButton(onClick = onPrev) { Text("‹", fontSize = 20.sp) }
        TextButton(onClick = onToday) { Text("今天", fontSize = 13.sp) }
        TextButton(onClick = onNext) { Text("›", fontSize = 20.sp) }
    }
}

/* ---------------- 月视图 ---------------- */

private val WEEKDAY_NAMES = listOf("一", "二", "三", "四", "五", "六", "日")

@Composable
private fun MonthGrid(
    tasks: List<TaskEntity>,
    lists: List<ListEntity>,
    anchor: LocalDate,
    onOpenTask: (String) -> Unit,
    onCreateAt: (String, String?, String?) -> Unit,
) {
    val today = DateUtils.today()
    val first = anchor.withDayOfMonth(1)
    val gridStart = first.minusDays((first.dayOfWeek.value - 1).toLong()) // 周一开头
    val tasksByDate = tasks.groupBy { it.dueDate.orEmpty() }
        .mapValues { (_, list) -> list.sortedBy { it.dueTime ?: "99:99" } }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            WEEKDAY_NAMES.forEach {
                Text(
                    it,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        // 固定 6 行覆盖任何月份
        repeat(6) { row ->
            Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                repeat(7) { col ->
                    val date = gridStart.plusDays((row * 7 + col).toLong())
                    val dateStr = date.toString()
                    val inMonth = dateStr.startsWith("%04d-%02d".format(anchor.year, anchor.monthValue))
                    val dayTasks = tasksByDate[dateStr].orEmpty()
                    MonthCell(
                        date = date,
                        dateStr = dateStr,
                        inMonth = inMonth,
                        isToday = dateStr == today,
                        tasks = dayTasks,
                        lists = lists,
                        onOpenTask = onOpenTask,
                        onCreateAt = onCreateAt,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthCell(
    date: LocalDate,
    dateStr: String,
    inMonth: Boolean,
    isToday: Boolean,
    tasks: List<TaskEntity>,
    lists: List<ListEntity>,
    onOpenTask: (String) -> Unit,
    onCreateAt: (String, String?, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .padding(1.dp)
            .background(
                if (inMonth) MaterialTheme.colorScheme.surface else Color.Transparent,
                RoundedCornerShape(6.dp),
            )
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline,
                RoundedCornerShape(6.dp),
            )
            .clickable { onCreateAt(dateStr, null, null) }
            .padding(2.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.then(
                        if (isToday) {
                            Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                        } else {
                            Modifier
                        },
                    ),
                ) {
                    Text(
                        date.dayOfMonth.toString(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            isToday -> MaterialTheme.colorScheme.onPrimary
                            inMonth -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        },
                        modifier = Modifier.padding(3.dp),
                    )
                }
            }
            tasks.take(3).forEach { task ->
                CalChip(
                    task = task,
                    listColor = listColorOf(lists, task.listId),
                    compact = false,
                    onClick = { onOpenTask(task.id) },
                )
            }
            if (tasks.size > 3) {
                Text("+${tasks.size - 3}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/* ---------------- 日视图 ---------------- */

@Composable
private fun DayView(
    tasks: List<TaskEntity>,
    lists: List<ListEntity>,
    anchor: LocalDate,
    onOpenTask: (String) -> Unit,
    onCreateAt: (String, String?, String?) -> Unit,
    onLongPress: (TaskEntity) -> Unit,
) {
    val date = anchor.toString()
    val dayTasks = tasks.filter { it.dueDate == date }
    val allDay = dayTasks.filter { it.dueTime.isNullOrBlank() }
    val timed = dayTasks.filter { !it.dueTime.isNullOrBlank() }
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(Unit) {
        val target = (java.time.LocalTime.now().hour - 2).coerceAtLeast(0)
        scrollState.scrollTo(with(density) { (WEEK_SLOT_DP * target).toPx().toInt() })
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().border(0.5.dp, MaterialTheme.colorScheme.outline)) {
            Text("全天", Modifier.width(40.dp).padding(vertical = 6.dp), style = MaterialTheme.typography.labelSmall)
            Column(Modifier.weight(1f).clickable { onCreateAt(date, null, null) }) {
                allDay.forEach { task ->
                    CalChip(task, listColorOf(lists, task.listId), compact = false, onClick = { onOpenTask(task.id) }, onLongClick = { onLongPress(task) })
                }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f).verticalScroll(scrollState)) {
            Box(Modifier.height(WEEK_SLOT_DP * WEEK_SLOTS)) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.width(40.dp)) {
                        repeat(WEEK_SLOTS) { h -> Text("%02d:00".format(h), fontSize = 9.sp, modifier = Modifier.height(WEEK_SLOT_DP).padding(start = 2.dp, top = 2.dp)) }
                    }
                    WeekDayColumn(date, timed, lists, date == DateUtils.today(), onOpenTask, onCreateAt, Modifier.weight(1f)) { onLongPress(it) }
                }
            }
        }
    }
}

/* ---------------- 议程视图 ---------------- */

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AgendaView(
    tasks: List<TaskEntity>,
    anchor: LocalDate,
    onOpenTask: (String) -> Unit,
    onCreateAt: (String, String?, String?) -> Unit,
    onLongPress: (TaskEntity) -> Unit,
) {
    val grouped = tasks.filter { !it.dueDate.isNullOrBlank() && it.dueDate!! >= anchor.toString() }
        .groupBy { it.dueDate!! }.toSortedMap()
    if (grouped.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("暂无后续安排", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { onCreateAt(anchor.toString(), null, null) }) { Text("＋ 添加任务") }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        grouped.forEach { (date, dayTasks) ->
            item(key = "date-$date") {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (date == DateUtils.today()) "今天" else DateUtils.formatDue(date), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onCreateAt(date, null, null) }) { Text("＋") }
                }
            }
            items(dayTasks.sortedBy { it.dueTime ?: "99:99" }, key = { it.id }) { task ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp)
                        .combinedClickable(onClick = { onOpenTask(task.id) }, onLongClick = { onLongPress(task) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.width(64.dp)) {
                        Text(task.dueTime ?: "全天", style = MaterialTheme.typography.bodyMedium)
                        task.dueEndTime?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    Text(task.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, textDecoration = if (task.completed) TextDecoration.LineThrough else null)
                    if (task.isHighPriority) Text("★", color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
        item { Text("长按任务可改期或取消计划日期", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp)) }
    }
}

/* ---------------- 周视图 ---------------- */

@Composable
private fun WeekGrid(
    tasks: List<TaskEntity>,
    lists: List<ListEntity>,
    anchor: LocalDate,
    onOpenTask: (String) -> Unit,
    onCreateAt: (String, String?, String?) -> Unit,
) {
    val today = DateUtils.today()
    val weekStart = anchor.minusDays((anchor.dayOfWeek.value - 1).toLong())
    val days = (0 until 7).map { weekStart.plusDays(it.toLong()) }
    val weekTasks = tasks.filter { it.dueDate in days.map { d -> d.toString() } }

    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    // 打开时滚动到当前时段附近
    LaunchedEffect(Unit) {
        val target = (java.time.LocalTime.now().hour - 2).coerceAtLeast(0)
        scrollState.scrollTo(with(density) { (WEEK_SLOT_DP * target).toPx().toInt() })
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 星期表头
        Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(40.dp))
            days.forEach { d ->
                val isToday = d.toString() == today
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        WEEKDAY_NAMES[d.dayOfWeek.value - 1],
                        fontSize = 11.sp,
                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        d.dayOfMonth.toString(),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isToday) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier
                            .then(if (isToday) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                            .padding(2.dp),
                    )
                }
            }
        }
        // 全天行（无任务时间的任务）
        Row(
            modifier = Modifier.fillMaxWidth().border(0.5.dp, MaterialTheme.colorScheme.outline),
        ) {
            Text(
                "全天",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.width(40.dp).padding(vertical = 6.dp),
            )
            days.forEach { d ->
                val dateStr = d.toString()
                val allDay = weekTasks.filter { it.dueDate == dateStr && it.dueTime.isNullOrBlank() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onCreateAt(dateStr, null, null) }
                        .padding(1.dp),
                ) {
                    allDay.forEach { task ->
                        CalChip(
                            task = task,
                            listColor = listColorOf(lists, task.listId),
                            compact = true,
                            onClick = { onOpenTask(task.id) },
                        )
                    }
                }
            }
        }
        // 小时槽 + 事件块（垂直滚动）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
        ) {
            Box(modifier = Modifier.height(WEEK_SLOT_DP * WEEK_SLOTS)) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // 时间刻度列（先定高再内边距，保证与小时槽节距对齐）
                    Column(modifier = Modifier.width(40.dp)) {
                        repeat(WEEK_SLOTS) { h ->
                            Text(
                                "%02d:00".format(h),
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.height(WEEK_SLOT_DP).padding(start = 2.dp, top = 2.dp),
                            )
                        }
                    }
                    days.forEach { d ->
                        val dateStr = d.toString()
                        val timed = weekTasks.filter { it.dueDate == dateStr && !it.dueTime.isNullOrBlank() }
                        WeekDayColumn(
                            dateStr = dateStr,
                            timed = timed,
                            lists = lists,
                            isToday = dateStr == today,
                            onOpenTask = onOpenTask,
                            onCreateAt = onCreateAt,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                // 当前时刻红线（仅本周）
                if (days.any { it.toString() == today }) {
                    val now = java.time.LocalTime.now()
                    val y = ((now.hour * 60 + now.minute) / 60f * 26f).dp
                    Box(
                        modifier = Modifier
                            .offset(x = 40.dp, y = y)
                            .fillMaxWidth()
                            .height(1.5.dp)
                            .background(MaterialTheme.colorScheme.error),
                    )
                }
            }
        }
    }
}

/** 一天的时间任务列：24 个小时槽（点击新建）+ 绝对定位事件块（泳道防重叠） */
@Composable
private fun WeekDayColumn(
    dateStr: String,
    timed: List<TaskEntity>,
    lists: List<ListEntity>,
    isToday: Boolean,
    onOpenTask: (String) -> Unit,
    onCreateAt: (String, String?, String?) -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: ((TaskEntity) -> Unit)? = null,
) {
    // 泳道分配：同一时段重叠的任务并排显示
    val laneEnds = mutableListOf<Int>()
    val placed = timed.sortedBy { toMin(it.dueTime!!) }.map { task ->
        val start = toMin(task.dueTime!!)
        val end = task.dueEndTime?.let { if (toMin(it) > start) toMin(it) else start + 60 } ?: start + 60
        var lane = laneEnds.indexOfFirst { it <= start }
        if (lane == -1) {
            lane = laneEnds.size
            laneEnds.add(0)
        }
        laneEnds[lane] = end
        Triple(task, start, lane)
    }
    val lanes = laneEnds.size.coerceAtLeast(1)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isToday) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f) else Color.Transparent),
    ) {
        // 小时槽背景（点击新建，结束时间默认 +1 小时）
        Column(modifier = Modifier.fillMaxSize()) {
            repeat(WEEK_SLOTS) { h ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WEEK_SLOT_DP)
                        .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        .clickable {
                            val hm = "%02d:00".format(h)
                            onCreateAt(dateStr, hm, "%02d:00".format((h + 1).coerceAtMost(23)))
                        },
                )
            }
        }
        // 事件块层：Row + weight 实现泳道并排（同一时段重叠任务不遮挡）
        placed.forEach { (task, startMin, lane) ->
            val top = (startMin / 60f * 26f).dp
            val endMin = task.dueEndTime?.let { if (toMin(it) > startMin) toMin(it) else startMin + 60 }
                ?: startMin + 60
            val height = ((endMin - startMin) / 60f * 26f).dp.coerceAtLeast(16.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .offset(y = top),
            ) {
                repeat(lane) { Spacer(Modifier.weight(1f)) }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onOpenTask(task.id) },
                ) {
                    CalChip(
                        task = task,
                        listColor = listColorOf(lists, task.listId),
                        compact = false,
                        onClick = { onOpenTask(task.id) },
                        showTime = true,
                        onLongClick = onLongClick?.let { callback -> { callback(task) } },
                    )
                }
                repeat(lanes - lane - 1) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private fun toMin(hm: String): Int {
    val parts = hm.split(":")
    return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
}

/* ---------------- 事件块 chip ---------------- */

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CalChip(
    task: TaskEntity,
    listColor: Color,
    compact: Boolean,
    onClick: () -> Unit,
    showTime: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val overdue = DateUtils.isOverdue(task.dueDate)
    val time = task.dueTime?.let { it + (task.dueEndTime?.let { e -> "–$e" } ?: "") }.orEmpty()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(0.5.dp)
            .background(
                if (task.completed) {
                    MaterialTheme.colorScheme.surfaceVariant
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f)
                },
                RoundedCornerShape(4.dp),
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(if (compact) 10.dp else 12.dp)
                    .background(
                        when {
                            task.completed -> MaterialTheme.colorScheme.onSurfaceVariant
                            overdue -> MaterialTheme.colorScheme.error
                            else -> listColor
                        },
                    ),
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = buildString {
                    if (showTime || !compact) {
                        if (time.isNotEmpty()) append("$time ")
                    }
                    if (task.isHighPriority) append("⭐")
                    append(task.title)
                },
                fontSize = if (compact) 9.sp else 10.sp,
                lineHeight = if (compact) 11.sp else 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                color = when {
                    task.completed -> MaterialTheme.colorScheme.onSurfaceVariant
                    overdue -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}

private fun listColorOf(lists: List<ListEntity>, listId: String?): Color {
    val color = lists.find { it.id == listId }?.color ?: return Color(0xFF2564CF)
    return runCatching { Color(android.graphics.Color.parseColor(color)) }
        .getOrDefault(Color(0xFF2564CF))
}

/* ---------------- 日期工具 ---------------- */

/** 前后导航：月视图 ±1 月（锚定 1 日），周视图 ±7 天 */
private fun shift(anchor: LocalDate, viewMode: String, sign: Int): LocalDate =
    if (viewMode == "month") {
        anchor.withDayOfMonth(1).plusMonths(sign.toLong())
    } else if (viewMode == "week") {
        anchor.plusDays((sign * 7).toLong())
    } else {
        anchor.plusDays(sign.toLong())
    }

private fun calendarTitle(anchor: LocalDate, viewMode: String): String = when (viewMode) {
    "month" -> "${anchor.year}年${anchor.monthValue}月"
    "week" -> weekRangeTitle(anchor)
    else -> "${anchor.monthValue}月${anchor.dayOfMonth}日 ${listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[anchor.dayOfWeek.value - 1]}"
}

/** 周区间标题：同月 "M月d日 – d日"，跨月 "M月d日 – M月d日"，跨年补年份 */
private fun weekRangeTitle(anchor: LocalDate): String {
    val start = anchor.minusDays((anchor.dayOfWeek.value - 1).toLong())
    val end = start.plusDays(6)
    return when {
        start.year != end.year -> "${start.year}年${start.monthValue}月${start.dayOfMonth}日 – ${end.year}年${end.monthValue}月${end.dayOfMonth}日"
        start.monthValue != end.monthValue -> "${start.monthValue}月${start.dayOfMonth}日 – ${end.monthValue}月${end.dayOfMonth}日"
        else -> "${start.monthValue}月${start.dayOfMonth}日 – ${end.dayOfMonth}日"
    }
}
