package com.cloudtodo.android.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.domain.model.FilterSpec
import com.cloudtodo.android.domain.model.TaskFilter
import com.cloudtodo.android.ui.AppSection
import com.cloudtodo.android.ui.MainUiState
import com.cloudtodo.android.ui.MainViewModel

/** 导航栏中展示的智能列表（与抽屉一致） */
private val RAIL_SMART_FILTERS = listOf(
    TaskFilter.MY_DAY,
    TaskFilter.IMPORTANT,
    TaskFilter.PLANNED,
    TaskFilter.CALENDAR,
    TaskFilter.ALL,
    TaskFilter.COMPLETED,
    TaskFilter.TRASH,
)

/**
 * 常驻导航栏（宽屏 / 折叠屏展开时替代抽屉做快速切换）。
 *
 * 只承载「智能列表 + 用户清单」的快速跳转；新建清单 / 分组 / 退出登录仍在
 * 列表栏顶栏的 ☰ 抽屉里，避免与列表编辑弹窗的状态重复。
 */
@Composable
fun AdaptiveNavigationRail(
    state: MainUiState,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RAIL_SMART_FILTERS.forEach { filter ->
                RailEntry(
                    icon = filter.icon,
                    label = filter.label,
                    selected = state.section == AppSection.TASKS && state.filter.filter == filter,
                    badge = railBadge(filter, state),
                    onClick = { viewModel.setFilter(FilterSpec(filter)) },
                )
            }

            HorizontalDivider(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
            RailEntry(
                icon = "⏱",
                label = "专注",
                selected = state.section == AppSection.FOCUS,
                onClick = { viewModel.setSection(AppSection.FOCUS) },
            )
            RailEntry(
                icon = "✅",
                label = "习惯",
                selected = state.section == AppSection.HABITS,
                onClick = { viewModel.setSection(AppSection.HABITS) },
            )

            HorizontalDivider(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )

            state.lists.forEach { list ->
                RailEntry(
                    icon = list.icon ?: "📄",
                    label = list.name,
                    selected = state.filter.filter == TaskFilter.LIST &&
                            state.filter.listId == list.id,
                    onClick = { viewModel.setFilter(FilterSpec(TaskFilter.LIST, list.id)) },
                )
            }

            // 标签分组（清单之后，窄导航栏用 # 字形 + 名称）
            if (state.tags.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
                state.tags.forEach { tag ->
                    RailEntry(
                        icon = "#",
                        label = tag.name,
                        selected = state.filter.filter == TaskFilter.TAG &&
                                state.filter.tagId == tag.id,
                        badge = state.tagCounts[tag.id] ?: 0,
                        onClick = { viewModel.setFilter(FilterSpec(TaskFilter.TAG, tagId = tag.id)) },
                    )
                }
            }
        }
    }
}

/** 智能列表的角标数量 */
private fun railBadge(filter: TaskFilter, state: MainUiState): Int = when (filter) {
    TaskFilter.MY_DAY -> state.counts.myDay
    TaskFilter.IMPORTANT -> state.counts.important
    TaskFilter.COMPLETED -> state.counts.completed
    TaskFilter.TRASH -> state.counts.trash
    else -> 0
}

/** 导航栏单项：图标 + 文字 + 可选计数角标 */
@Composable
private fun RailEntry(
    icon: String,
    label: String,
    selected: Boolean,
    badge: Int = 0,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Text(icon, style = MaterialTheme.typography.titleMedium)
            if (badge > 0) {
                Text(
                    text = badge.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 4.dp)
                        .height(14.dp),
                )
            }
        }
        Spacer(Modifier.height(1.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
