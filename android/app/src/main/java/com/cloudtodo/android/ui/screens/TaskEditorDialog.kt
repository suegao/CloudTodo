package com.cloudtodo.android.ui.screens

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.data.local.db.entity.ListEntity
import com.cloudtodo.android.data.local.db.entity.TagEntity
import com.cloudtodo.android.data.remote.dto.SmartParseDto
import com.cloudtodo.android.domain.model.ParsedRepeatResolver
import com.cloudtodo.android.domain.model.RepeatRules
import com.cloudtodo.android.domain.model.TaskDraft
import com.cloudtodo.android.domain.model.TaskPriority
import com.cloudtodo.android.ui.MainViewModel
import com.cloudtodo.android.util.DateUtils
import com.cloudtodo.android.util.SmartParser
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** 完整添加任务：智能预览 + 清单/标签/优先级/日期/起止时间/提醒/重复/备注/步骤。 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AddTaskDialog(
    initialListId: String?,
    lists: List<ListEntity>,
    tags: List<TagEntity>,
    initialTagIds: List<String>,
    prefill: TaskPrefill?,
    viewModel: MainViewModel,
    onCreate: (TaskDraft, List<String>, List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var listId by remember { mutableStateOf(initialListId) }
    var tagIds by remember { mutableStateOf(initialTagIds) }
    var priority by remember { mutableStateOf(TaskPriority.NONE) }
    var dueDate by remember { mutableStateOf(prefill?.date) }
    var dueTime by remember { mutableStateOf(prefill?.time) }
    var dueEndTime by remember { mutableStateOf(prefill?.endTime) }
    var reminderAt by remember { mutableStateOf<String?>(null) }
    var repeatType by remember { mutableStateOf("NONE") }
    var repeatInterval by remember { mutableStateOf(1) }
    var repeatWeekdays by remember { mutableStateOf<String?>(null) }
    var repeatDay by remember { mutableStateOf<Int?>(null) }
    var repeatUntil by remember { mutableStateOf<String?>(null) }
    var repeatCount by remember { mutableStateOf<Int?>(null) }
    var repeatManuallySelected by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf(listOf<String>()) }
    var newStep by remember { mutableStateOf("") }
    var parsed by remember { mutableStateOf(SmartParseDto()) }
    var parsedInput by remember { mutableStateOf("") }
    var showDate by remember { mutableStateOf(false) }
    var showDueTime by remember { mutableStateOf(false) }
    var showEndTime by remember { mutableStateOf(false) }
    var showRepeat by remember { mutableStateOf(false) }
    var listMenu by remember { mutableStateOf(false) }

    LaunchedEffect(input) {
        if (input.isBlank()) {
            parsed = SmartParseDto()
            parsedInput = input
            return@LaunchedEffect
        }
        val local = SmartParser.parse(input)
        parsed = local
        parsedInput = input
        delay(250)
        viewModel.parseSmart(input) { result -> if (result.title.isNotBlank() || result.tokens.isNotEmpty()) parsed = result }
    }

    fun removeToken(raw: String, start: Int, end: Int) {
        val from = if (start >= 0 && end in start..input.length && input.substring(start, end) == raw) start else input.indexOf(raw)
        if (from >= 0) input = input.removeRange(from, from + raw.length).replace(Regex("\\s{2,}"), " ")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加任务") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("任务标题") },
                    placeholder = { Text("如：明天下午3点开会 #工作 @项目 !") },
                    modifier = Modifier.fillMaxWidth(),
                )
                val active = if (parsedInput == input) parsed else SmartParser.parse(input)
                if (active.tokens.isNotEmpty()) {
                    Text("已识别智能语法，点击标签可取消该项", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        active.tokens.forEach { token ->
                            FilterChip(
                                selected = true,
                                onClick = { removeToken(token.raw, token.start, token.end) },
                                label = { Text("${token.label ?: token.raw} ×") },
                            )
                        }
                    }
                }

                Text("所属清单", style = MaterialTheme.typography.labelMedium)
                BoxMenu {
                    OutlinedButton(onClick = { listMenu = true }) {
                        Text(lists.firstOrNull { it.id == listId }?.name ?: "未归类")
                    }
                    DropdownMenu(expanded = listMenu, onDismissRequest = { listMenu = false }) {
                        DropdownMenuItem(text = { Text("未归类") }, onClick = { listId = null; listMenu = false })
                        lists.forEach { list ->
                            DropdownMenuItem(text = { Text("${list.icon ?: "📄"} ${list.name}") }, onClick = { listId = list.id; listMenu = false })
                        }
                    }
                }

                Text("标签", style = MaterialTheme.typography.labelMedium)
                if (tags.isEmpty()) Text("暂无标签，可在标题中输入 #标签名", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tags.forEach { tag ->
                        FilterChip(
                            selected = tag.id in tagIds,
                            onClick = { tagIds = if (tag.id in tagIds) tagIds - tag.id else tagIds + tag.id },
                            label = { Text("# ${tag.name}") },
                        )
                    }
                }

                Text("优先级", style = MaterialTheme.typography.labelMedium)
                PrioritySelector(selected = priority, onSelect = { priority = it })

                Text("日期与时间", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = dueDate != null, onClick = { showDate = true }, label = { Text(dueDate ?: "选择日期") })
                    FilterChip(selected = dueTime != null, onClick = { showDueTime = true }, label = { Text(dueTime ?: "开始时间") })
                    FilterChip(selected = dueEndTime != null, onClick = { showEndTime = true }, label = { Text(dueEndTime ?: "结束时间") })
                    if (dueDate != null || dueTime != null || dueEndTime != null) {
                        FilterChip(selected = false, onClick = { dueDate = null; dueTime = null; dueEndTime = null }, label = { Text("清除") })
                    }
                }

                Text("提醒快捷项", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = false, onClick = { reminderAt = null }, label = { Text("不提醒") })
                    FilterChip(selected = false, onClick = {
                        val date = dueDate ?: DateUtils.today()
                        reminderAt = "${date}T${dueTime ?: "09:00"}"
                    }, label = { Text("任务时间") })
                    FilterChip(selected = false, onClick = { reminderAt = "${dueDate ?: DateUtils.today()}T09:00" }, label = { Text("当天 09:00") })
                    FilterChip(selected = false, onClick = { reminderAt = "${DateUtils.plusDays(DateUtils.today(), 1)}T09:00" }, label = { Text("明天 09:00") })
                    FilterChip(selected = false, onClick = { reminderAt = DateUtils.reminderAfterMinutes(60) }, label = { Text("1 小时后") })
                }
                Text(reminderAt?.replace('T', ' ') ?: "未设置提醒", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("重复：${repeatLabel(repeatType, repeatWeekdays)}", modifier = Modifier.weight(1f))
                    TextButton(onClick = { showRepeat = true }) { Text("自定义") }
                }

                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth())
                Text("步骤", style = MaterialTheme.typography.labelMedium)
                steps.forEachIndexed { index, step ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}. $step", modifier = Modifier.weight(1f))
                        TextButton(onClick = { steps = steps - step }) { Text("删除") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newStep, onValueChange = { newStep = it }, label = { Text("添加步骤") }, singleLine = true, modifier = Modifier.weight(1f))
                    TextButton(onClick = { if (newStep.isNotBlank()) { steps = steps + newStep.trim(); newStep = "" } }) { Text("添加") }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = input.isNotBlank(),
                onClick = {
                    val active = if (parsedInput == input) parsed else SmartParser.parse(input)
                    val parsedList = active.listName?.let { name -> lists.firstOrNull { it.name == name }?.id }
                    val parsedPriority = TaskPriority.from(active.priority, active.important)
                    val manualRepeat = RepeatRules.validate(repeatType, repeatInterval, repeatWeekdays, repeatDay, repeatUntil, repeatCount, null)
                    val resolvedRepeat = ParsedRepeatResolver.resolve(active, manualRepeat, repeatManuallySelected)
                    onCreate(
                        TaskDraft(
                            title = active.title.ifBlank { input.trim() },
                            listId = parsedList ?: listId,
                            notes = notes.trim().takeIf { it.isNotEmpty() },
                            dueDate = active.dueDate ?: dueDate,
                            dueTime = active.dueTime ?: dueTime,
                            dueEndTime = if (active.dueTime == null) dueEndTime else null,
                            reminderAt = reminderAt,
                            priority = if (parsedPriority != TaskPriority.NONE) parsedPriority else priority,
                            repeatType = resolvedRepeat.type,
                            repeatInterval = resolvedRepeat.interval,
                            repeatWeekdays = resolvedRepeat.weekdays,
                            repeatDayOfMonth = resolvedRepeat.dayOfMonth,
                            repeatUntil = resolvedRepeat.until,
                            repeatCount = resolvedRepeat.count,
                            repeatOccurrence = resolvedRepeat.occurrence,
                            tagIds = tagIds,
                        ),
                        steps,
                        active.tagNames,
                    )
                    onDismiss()
                },
            ) { Text("添加") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )

    if (showDate) {
        val millis = dueDate?.let { runCatching { LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull() }
        val state = rememberDatePickerState(initialSelectedDateMillis = millis)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { dueDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    showDate = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("取消") } },
        ) { DatePicker(state = state) }
    }
    if (showDueTime) TaskTimePickerDialog("开始时间", dueTime?.substring(0, 2)?.toIntOrNull() ?: 9, dueTime?.substring(3, 5)?.toIntOrNull() ?: 0, { h, m -> dueTime = "%02d:%02d".format(h, m); showDueTime = false }, { showDueTime = false })
    if (showEndTime) TaskTimePickerDialog("结束时间", dueEndTime?.substring(0, 2)?.toIntOrNull() ?: 10, dueEndTime?.substring(3, 5)?.toIntOrNull() ?: 0, { h, m -> dueEndTime = "%02d:%02d".format(h, m); showEndTime = false }, { showEndTime = false })
    if (showRepeat) RepeatRuleDialog(repeatType, repeatInterval, repeatWeekdays, repeatDay, repeatUntil, repeatCount, { showRepeat = false }) { type, interval, days, day, until, count ->
        repeatType = type; repeatInterval = interval; repeatWeekdays = days; repeatDay = day; repeatUntil = until; repeatCount = count; repeatManuallySelected = true; showRepeat = false
    }
}

@Composable
private fun BoxMenu(content: @Composable () -> Unit) = content()
