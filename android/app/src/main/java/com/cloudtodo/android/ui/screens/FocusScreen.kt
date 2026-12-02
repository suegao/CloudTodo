package com.cloudtodo.android.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.data.local.db.entity.FocusSessionEntity
import com.cloudtodo.android.data.prefs.FocusDurations
import com.cloudtodo.android.domain.model.FocusStats
import com.cloudtodo.android.ui.MainViewModel
import java.time.LocalDate

private val FOCUS_MODES = listOf("focus" to "专注", "short" to "短休息", "long" to "长休息")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val timer by viewModel.focusTimer.collectAsState()
    val sessions by viewModel.focusSessions.collectAsState()
    val durations by viewModel.focusDurations.collectAsState()
    val mainState by viewModel.mainState.collectAsState()
    var mode by remember { mutableStateOf("focus") }
    var selectedTaskId by remember { mutableStateOf<String?>(null) }
    var noiseEnabled by remember { mutableStateOf(false) }
    var taskMenu by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showEndDialog by remember { mutableStateOf(false) }
    var draftDurations by remember { mutableStateOf(durations) }

    val activeMode = timer?.mode ?: mode
    val totalSeconds = timer?.totalSeconds ?: minutesFor(activeMode, durations) * 60
    val remainingSeconds = timer?.remainingSeconds ?: totalSeconds
    val running = timer?.running ?: false
    val activeTaskId = timer?.taskId ?: selectedTaskId
    val activeNoise = timer?.noiseEnabled ?: noiseEnabled
    val tasks = mainState.tasks.filter { !it.completed && !it.deleted }
    val selectedTask = tasks.firstOrNull { it.id == activeTaskId }
    val today = remember { LocalDate.now() }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("专注") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { draftDurations = durations; showSettings = true }) { Text("时长设置") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FOCUS_MODES.forEach { (key, label) ->
                    FilterChip(
                        selected = activeMode == key,
                        onClick = { if (timer == null) mode = key },
                        label = { Text(label) },
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            FocusRing(
                progress = if (totalSeconds > 0) 1f - remainingSeconds.toFloat() / totalSeconds else 0f,
                time = formatClock(remainingSeconds),
                state = when {
                    running -> "正在进行"
                    remainingSeconds <= 0 -> "已完成"
                    remainingSeconds < totalSeconds -> "已暂停"
                    else -> "准备开始"
                },
            )

            Spacer(Modifier.height(16.dp))
            Box {
                OutlinedButton(onClick = { if (timer == null) taskMenu = true }) {
                    Text(selectedTask?.title ?: "不关联任务")
                }
                DropdownMenu(expanded = taskMenu, onDismissRequest = { taskMenu = false }) {
                    DropdownMenuItem(text = { Text("不关联任务") }, onClick = { selectedTaskId = null; taskMenu = false })
                    tasks.forEach { task ->
                        DropdownMenuItem(
                            text = { Text(task.title, maxLines = 1) },
                            onClick = { selectedTaskId = task.id; taskMenu = false },
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = activeNoise,
                    onCheckedChange = {
                        if (timer == null) noiseEnabled = it else viewModel.setFocusNoise(it)
                    },
                    enabled = activeMode == "focus",
                )
                Spacer(Modifier.width(8.dp))
                Text("白噪音")
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        when {
                            timer == null -> viewModel.startFocus(activeMode, selectedTaskId, noiseEnabled)
                            running -> viewModel.pauseFocus()
                            else -> viewModel.resumeFocus()
                        }
                    },
                ) {
                    Text(when {
                        running -> "暂停"
                        timer != null -> "继续"
                        else -> if (activeMode == "focus") "开始专注" else "开始休息"
                    })
                }
                if (timer != null) {
                    OutlinedButton(onClick = { showEndDialog = true }) { Text("结束") }
                }
            }

            Spacer(Modifier.height(24.dp))
            FocusStatsCard(sessions, today)
            Spacer(Modifier.height(16.dp))
            FocusHistoryCard(sessions)
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("专注时长设置") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DurationField("专注（分钟）", draftDurations.focus) { draftDurations = draftDurations.copy(focus = it) }
                    DurationField("短休息（分钟）", draftDurations.short) { draftDurations = draftDurations.copy(short = it) }
                    DurationField("长休息（分钟）", draftDurations.long) { draftDurations = draftDurations.copy(long = it) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (draftDurations.focus in 1..120 && draftDurations.short in 1..120 && draftDurations.long in 1..120) {
                        viewModel.saveFocusDurations(draftDurations)
                        showSettings = false
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showSettings = false }) { Text("取消") } },
        )
    }

    if (showEndDialog) {
        AlertDialog(
            onDismissRequest = { showEndDialog = false },
            title = { Text("结束本次专注？") },
            text = { Text("已专注 ${formatMinutes(totalSeconds - remainingSeconds)}。可以保存为提前结束记录，或直接丢弃。") },
            confirmButton = {
                TextButton(onClick = { showEndDialog = false; viewModel.stopFocus() }) { Text("保存记录") }
            },
            dismissButton = {
                TextButton(onClick = { showEndDialog = false; viewModel.discardFocus() }) { Text("丢弃") }
            },
        )
    }
}

@Composable
private fun FocusRing(progress: Float, time: String, state: String) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    Box(modifier = Modifier.size(248.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, -90f, 360f, false, Offset(inset, inset), arcSize, Stroke(stroke, cap = StrokeCap.Round))
            drawArc(primary, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize, Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(time, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.SemiBold)
            Text(state, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FocusStatsCard(sessions: List<FocusSessionEntity>, today: LocalDate) {
    val stats = FocusStats.lastDays(sessions, today)
    val maxMinutes = maxOf(25, stats.maxOf { it.minutes })
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("近 7 天", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(132.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                stats.forEach { stat ->
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight((stat.minutes.toFloat() / maxMinutes).coerceAtLeast(0.03f))
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(stat.date.toString().takeLast(5).replace("-", "/"), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Text("今日 ${FocusStats.todayMinutes(sessions, today)} 分钟")
                Text("完成 ${FocusStats.todayCompleted(sessions, today)} 个")
            }
        }
    }
}

@Composable
private fun FocusHistoryCard(sessions: List<FocusSessionEntity>) {
    val recent = sessions.filter { !it.deleted }.sortedByDescending { it.startedAt }.take(8)
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("最近记录", style = MaterialTheme.typography.titleMedium)
            if (recent.isEmpty()) {
                Text("还没有专注记录", modifier = Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                recent.forEach { session ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(session.taskTitle, maxLines = 1, modifier = Modifier.weight(1f))
                        Text("${formatMinutes(session.actualDurationSeconds)} · ${if (session.status == "COMPLETED") "完成" else "提前结束"}")
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationField(label: String, value: Int, onChange: (Int) -> Unit) {
    OutlinedTextField(
        value = value.toString(),
        onValueChange = { onChange(it.toIntOrNull() ?: 0) },
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun minutesFor(mode: String, durations: FocusDurations): Int = when (mode) {
    "short" -> durations.short
    "long" -> durations.long
    else -> durations.focus
}

private fun formatClock(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    return "%02d:%02d".format(safe / 60, safe % 60)
}

private fun formatMinutes(seconds: Int): String {
    val minutes = (seconds / 60f).toInt()
    return if (minutes > 0) "$minutes 分钟" else "不足 1 分钟"
}
