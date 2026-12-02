package com.cloudtodo.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.data.local.db.entity.HabitCheckinEntity
import com.cloudtodo.android.data.local.db.entity.HabitEntity
import com.cloudtodo.android.domain.model.HabitStats
import com.cloudtodo.android.ui.MainViewModel
import java.time.LocalDate

private val HABIT_ICONS = listOf("📚", "💧", "🏃", "🧘", "✍️", "🌱", "🛌", "🎧", "🥗", "🧹")
private val HABIT_COLORS = listOf("#3b6fd4", "#107c10", "#d13438", "#ffb900", "#8764b8", "#00b7c3", "#e86a92")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HabitScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val habits by viewModel.habits.collectAsState()
    val checkins by viewModel.habitCheckins.collectAsState()
    val today = remember { LocalDate.now() }
    var showEdit by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<HabitEntity?>(null) }
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf(HABIT_ICONS[0]) }
    var color by remember { mutableStateOf(HABIT_COLORS[0]) }
    var archived by remember { mutableStateOf(false) }

    val active = habits.filter { !it.deleted && !it.archived }
    val archivedHabits = habits.filter { !it.deleted && it.archived }
    val checkedDates = checkins.filter { !it.deleted && it.completed }.map { it.checkinDate }.toSet()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("习惯") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        editing = null; name = ""; icon = HABIT_ICONS[0]; color = HABIT_COLORS[0]; archived = false
                        showEdit = true
                    }) { Icon(Icons.Filled.Add, contentDescription = "新建习惯") }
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
        ) {
            Text(
                "今天完成 ${active.count { isChecked(it, checkins, today) }} / ${active.size}",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(12.dp))
            if (active.isEmpty()) {
                Text("还没有习惯，先创建一个小小的开始。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                active.forEach { habit ->
                    HabitRow(
                        habit = habit,
                        done = isChecked(habit, checkins, today),
                        streak = HabitStats.currentStreak(checkinsFor(habit, checkins), today),
                        onToggle = { viewModel.toggleHabitCheckin(habit.id) },
                        onEdit = {
                            editing = habit; name = habit.name; icon = habit.icon ?: HABIT_ICONS[0]
                            color = habit.color ?: HABIT_COLORS[0]; archived = habit.archived; showEdit = true
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }

            if (archivedHabits.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("已归档", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                archivedHabits.forEach { habit ->
                    HabitRow(
                        habit = habit,
                        done = isChecked(habit, checkins, today),
                        streak = HabitStats.currentStreak(checkinsFor(habit, checkins), today),
                        onToggle = {},
                        onEdit = {
                            editing = habit; name = habit.name; icon = habit.icon ?: HABIT_ICONS[0]
                            color = habit.color ?: HABIT_COLORS[0]; archived = true; showEdit = true
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }

            Spacer(Modifier.height(16.dp))
            HabitMonthCard(checkedDates, today)
            Spacer(Modifier.height(8.dp))
            Text(
                "连续天数按今天（未打卡则从昨天）向前计算，断一天即重新开始。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showEdit) {
        AlertDialog(
            onDismissRequest = { showEdit = false },
            title = { Text(if (editing == null) "新建习惯" else "编辑习惯") },
            text = {
                Column(verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("习惯名称") },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("图标", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HABIT_ICONS.forEach { value ->
                            val selected = value == icon
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(8.dp))
                                    .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                    .clickable { icon = value },
                                contentAlignment = Alignment.Center,
                            ) { Text(value) }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("主题色", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HABIT_COLORS.forEach { value ->
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .background(parseHexColor(value), CircleShape)
                                    .border(if (value == color) 3.dp else 1.dp, if (value == color) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                                    .clickable { color = value },
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = archived, onCheckedChange = { archived = it })
                        Text("已归档")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) {
                        if (editing == null) viewModel.createHabit(name, icon, color)
                        else viewModel.updateHabit(editing!!.id, name, icon, color, archived)
                        showEdit = false
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showEdit = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun HabitRow(
    habit: HabitEntity,
    done: Boolean,
    streak: Int,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (done) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledIconToggleButton(checked = done, onCheckedChange = { onToggle() }, enabled = !habit.archived) {
                Icon(Icons.Filled.Check, contentDescription = if (done) "取消打卡" else "打卡")
            }
            Spacer(Modifier.size(10.dp))
            Text(habit.icon ?: "🌱", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.size(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(habit.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(
                    if (streak > 0) "连续 $streak 天" else if (done) "今天已打卡" else "今天还未打卡",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "编辑习惯") }
        }
    }
}

@Composable
private fun HabitMonthCard(checkedDates: Set<String>, today: LocalDate) {
    val first = today.withDayOfMonth(1)
    val mondayIndex = (first.dayOfWeek.value + 6) % 7
    val daysInMonth = today.lengthOfMonth()
    val cells = buildList {
        repeat(mondayIndex) { add(null) }
        (1..daysInMonth).forEach { day -> add(today.withDayOfMonth(day)) }
    }
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("本月完成", style = MaterialTheme.typography.titleMedium)
                Text("${HabitStats.monthCompletedDays(checkedDates, today)} 天", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(7),
                modifier = Modifier.fillMaxWidth().height(((cells.size + 6) / 7 * 44).dp),
                userScrollEnabled = false,
            ) {
                items(cells) { date ->
                    if (date == null) {
                        Spacer(Modifier.aspectRatio(1f))
                    } else {
                        val done = checkedDates.contains(date.toString())
                        Box(
                            modifier = Modifier.aspectRatio(1f).padding(3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(if (done) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(10.dp))
                                    .border(if (date == today) 2.dp else 0.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    date.dayOfMonth.toString(),
                                    color = if (done) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseHexColor(value: String): Color {
    val raw = value.removePrefix("#")
    val expanded = if (raw.length == 3) raw.map { "$it$it" }.joinToString("") else raw
    val rgb = expanded.toLong(16) and 0xFFFFFF
    return Color(0xFF000000 or rgb)
}

private fun isChecked(habit: HabitEntity, checkins: List<HabitCheckinEntity>, date: LocalDate): Boolean =
    checkins.any { !it.deleted && it.habitId == habit.id && it.checkinDate == date.toString() && it.completed }

private fun checkinsFor(habit: HabitEntity, checkins: List<HabitCheckinEntity>): Set<String> =
    checkins.filter { !it.deleted && it.habitId == habit.id && it.completed }.map { it.checkinDate }.toSet()
