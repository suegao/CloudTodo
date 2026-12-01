package com.cloudtodo.android.ui.screens

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.domain.model.RepeatRules
import com.cloudtodo.android.domain.model.TaskPriority
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

val REPEAT_OPTIONS = listOf(
    "NONE" to "不重复",
    "DAILY" to "每天",
    "WEEKLY" to "每周",
    "MONTHLY" to "每月",
    "YEARLY" to "每年",
)

fun repeatLabel(type: String?, weekdays: String? = null): String =
    if (type == "DAILY" && weekdays == RepeatRules.WORKDAYS) "工作日"
    else REPEAT_OPTIONS.firstOrNull { it.first == type }?.second ?: "不重复"

@Composable
fun PrioritySelector(selected: TaskPriority, onSelect: (TaskPriority) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TaskPriority.entries.forEach { priority ->
            FilterChip(
                selected = selected == priority,
                onClick = { onSelect(priority) },
                label = { Text(if (priority == TaskPriority.HIGH) "★ 高" else priority.label) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun RepeatRuleDialog(
    initialType: String,
    initialInterval: Int,
    initialWeekdays: String?,
    initialDayOfMonth: Int?,
    initialUntil: String?,
    initialCount: Int?,
    onDismiss: () -> Unit,
    onConfirm: (String, Int, String?, Int?, String?, Int?) -> Unit,
) {
    val initialRule = RepeatRules.normalize(initialType, initialInterval, initialWeekdays, initialDayOfMonth, initialUntil, initialCount, null)
    var type by remember { mutableStateOf(initialRule.type) }
    var interval by remember { mutableStateOf(initialRule.interval.toString()) }
    val weekdays = remember { mutableStateOf((initialRule.weekdays ?: "").split(',').mapNotNull(String::toIntOrNull).toSet()) }
    var day by remember { mutableStateOf(initialRule.dayOfMonth?.toString().orEmpty()) }
    var until by remember { mutableStateOf(initialRule.until.orEmpty()) }
    var count by remember { mutableStateOf(initialRule.count?.toString().orEmpty()) }
    var showDate by remember { mutableStateOf(false) }
    val intervalValue = interval.toIntOrNull()
    val dayValue = day.toIntOrNull()
    val countValue = count.toIntOrNull()
    val validationError = when {
        intervalValue == null || intervalValue < 1 -> "重复间隔必须大于 0"
        type == "MONTHLY" && day.isNotBlank() && (dayValue == null || dayValue !in 1..31) -> "每月几号必须在 1-31 之间"
        count.isNotBlank() && (countValue == null || countValue < 1) -> "重复次数必须大于 0"
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义重复") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    REPEAT_OPTIONS.forEach { (key, label) ->
                        FilterChip(
                            selected = type == key && !(key == "DAILY" && weekdays.value.sorted().joinToString(",") == RepeatRules.WORKDAYS),
                            onClick = {
                                type = key
                                if (key == "DAILY") weekdays.value = emptySet()
                            },
                            label = { Text(label) },
                        )
                    }
                    FilterChip(
                        selected = type == "DAILY" && weekdays.value.sorted().joinToString(",") == RepeatRules.WORKDAYS,
                        onClick = { type = "DAILY"; weekdays.value = RepeatRules.WORKDAYS.split(',').map(String::toInt).toSet() },
                        label = { Text("工作日") },
                    )
                }
                OutlinedTextField(
                    value = interval,
                    onValueChange = { interval = it.filter(Char::isDigit).take(3) },
                    label = { Text("重复间隔") },
                    supportingText = { if ((intervalValue ?: 0) < 1) Text("必须大于 0") },
                    isError = intervalValue == null || intervalValue < 1,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (type == "DAILY" || type == "WEEKLY") {
                    Text("重复星期", style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        (1..7).forEach { d ->
                            FilterChip(
                                selected = d in weekdays.value,
                                onClick = {
                                    if (d in weekdays.value) weekdays.value -= d else weekdays.value += d
                                },
                                label = { Text(listOf("一", "二", "三", "四", "五", "六", "日")[d - 1]) },
                            )
                        }
                    }
                }
                if (type == "MONTHLY") {
                    OutlinedTextField(
                        value = day,
                        onValueChange = { day = it.filter(Char::isDigit).take(2) },
                        label = { Text("每月几号（1–31）") },
                        supportingText = { if (day.isNotBlank() && (dayValue == null || dayValue !in 1..31)) Text("必须在 1-31 之间") },
                        isError = day.isNotBlank() && (dayValue == null || dayValue !in 1..31),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = count,
                    onValueChange = { count = it.filter(Char::isDigit).take(4) },
                    label = { Text("重复次数（可选）") },
                    supportingText = { if (count.isNotBlank() && (countValue == null || countValue < 1)) Text("必须大于 0") },
                    isError = count.isNotBlank() && (countValue == null || countValue < 1),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (validationError != null) {
                    Text(validationError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (until.isBlank()) "截止日期：不限" else "截止日期：$until", modifier = Modifier.weight(1f))
                    TextButton(onClick = { showDate = true }) { Text("选择") }
                    if (until.isNotBlank()) TextButton(onClick = { until = "" }) { Text("清除") }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = validationError == null,
                onClick = {
                    onConfirm(
                        type,
                        intervalValue ?: 1,
                        weekdays.value.sorted().joinToString(",").takeIf { it.isNotEmpty() },
                        day.toIntOrNull(),
                        until.takeIf { it.isNotBlank() },
                        count.toIntOrNull(),
                    )
                },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )

    if (showDate) {
        val initialMillis = until.takeIf { it.isNotBlank() }?.let {
            runCatching { LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { until = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    showDate = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("取消") } },
        ) { DatePicker(state = state) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskTimePickerDialog(title: String, initialHour: Int, initialMinute: Int, onOk: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initialHour.coerceIn(0, 23), initialMinute = initialMinute.coerceIn(0, 59), is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onOk(state.hour, state.minute) }) { Text("确定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
