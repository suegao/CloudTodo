package com.cloudtodo.android.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cloudtodo.android.BuildConfig
import com.cloudtodo.android.ServiceLocator
import com.cloudtodo.android.data.prefs.AppearanceMode
import com.cloudtodo.android.data.remote.ServerUrls
import com.cloudtodo.android.ui.MainUiState
import com.cloudtodo.android.ui.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onLogout: () -> Unit,
) {
    val appearance by ServiceLocator.settings.appearance.collectAsState(initial = AppearanceMode.SYSTEM)
    val fontScale by ServiceLocator.settings.fontScale.collectAsState(initial = 1f)
    val notifications by ServiceLocator.settings.notificationsEnabled.collectAsState(initial = true)
    val baseUrl by ServiceLocator.settings.baseUrl.collectAsState(initial = "")
    val email by ServiceLocator.settings.accountEmail.collectAsState(initial = "")
    val displayName by ServiceLocator.settings.accountName.collectAsState(initial = "")
    val lastSync by ServiceLocator.settings.lastSync.collectAsState(initial = "")
    var serverInput by remember(baseUrl) { mutableStateOf(baseUrl) }
    var serverError by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.setNotificationsEnabled(granted)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                windowInsets = TopAppBarDefaults.windowInsets,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsCard("外观") {
                Text("主题", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceMode.entries.forEach { mode ->
                        FilterChip(
                            selected = appearance == mode,
                            onClick = { viewModel.setAppearance(mode) },
                            label = { Text(mode.label) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("基础字号", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.9f to "小", 1f to "标准", 1.15f to "大").forEach { (scale, label) ->
                        FilterChip(
                            selected = fontScale == scale,
                            onClick = { viewModel.setFontScale(scale) },
                            label = { Text(label) },
                        )
                    }
                }
            }

            SettingsCard("提醒通知") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("任务提醒")
                        Text("到点发送通知；关闭后会清理已有闹钟", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = notifications,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.setNotificationsEnabled(enabled)
                            }
                        },
                    )
                }
            }

            SettingsCard("账号与服务器") {
                Text(displayName.ifBlank { "已登录账号" }, style = MaterialTheme.typography.titleSmall)
                Text(email.ifBlank { "未记录账号邮箱" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = serverInput,
                    onValueChange = { serverInput = it; serverError = null },
                    label = { Text("服务器地址") },
                    supportingText = { Text(serverError ?: "切换到不同服务器会清空本地数据、dirty 队列并要求重新登录") },
                    isError = serverError != null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        val normalized = runCatching { ServerUrls.normalize(serverInput) }
                        serverError = normalized.exceptionOrNull()?.message
                        normalized.getOrNull()?.let { viewModel.saveServer(it) }
                    }) { Text("保存地址") }
                    TextButton(onClick = onLogout) { Text("退出登录", color = MaterialTheme.colorScheme.error) }
                }
            }

            SettingsCard("同步") {
                Text(if (state.syncing) "正在同步…" else state.lastSyncText, style = MaterialTheme.typography.bodyMedium)
                Text(
                    lastSync.ifBlank { "尚无成功同步记录" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { viewModel.syncNow() }, enabled = !state.syncing) {
                    Text("重试同步")
                }
            }

            SettingsCard("关于") {
                Text("CloudTodo", style = MaterialTheme.typography.titleSmall)
                Text("版本 ${BuildConfig.VERSION_NAME} · 离线优先跨平台待办", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Microsoft To Do 风格 · Material 3", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
