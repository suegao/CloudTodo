package com.cloudtodo.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.domain.model.SearchDateFilter
import com.cloudtodo.android.domain.model.TaskPriority
import com.cloudtodo.android.ui.MainUiState
import com.cloudtodo.android.ui.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchFilterBar(state: MainUiState, viewModel: MainViewModel) {
    val spec = state.filter
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text("清单", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            state.lists.forEach { list ->
                FilterChip(
                    selected = spec.searchListId == list.id,
                    onClick = { viewModel.updateSearchFilters(listId = if (spec.searchListId == list.id) null else list.id) },
                    label = { Text("${list.icon ?: "📄"} ${list.name}") },
                )
            }
        }
        Text("标签", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            state.tags.forEach { tag ->
                FilterChip(
                    selected = spec.searchTagId == tag.id,
                    onClick = { viewModel.updateSearchFilters(tagId = if (spec.searchTagId == tag.id) null else tag.id) },
                    label = { Text("# ${tag.name}") },
                )
            }
        }
        Text("优先级与日期", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TaskPriority.entries.forEach { priority ->
                FilterChip(
                    selected = spec.searchPriority == priority,
                    onClick = { viewModel.updateSearchFilters(priority = if (spec.searchPriority == priority) null else priority) },
                    label = { Text(priority.label) },
                )
            }
            SearchDateFilter.entries.forEach { date ->
                FilterChip(
                    selected = spec.searchDate == date,
                    onClick = { viewModel.updateSearchFilters(date = if (spec.searchDate == date) null else date) },
                    label = { Text(date.label) },
                )
            }
            TextButton(onClick = { viewModel.updateSearchFilters(listId = null, tagId = null, priority = null, date = null) }) { Text("清除筛选") }
        }
    }
}
