package com.cloudtodo.android

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.cloudtodo.android.ServiceLocator
import com.cloudtodo.android.focus.FocusTimerService
import com.cloudtodo.android.ui.AppSection
import com.cloudtodo.android.ui.LoginUiState
import com.cloudtodo.android.ui.MainViewModel
import com.cloudtodo.android.ui.adaptive.AdaptiveHome
import com.cloudtodo.android.ui.adaptive.AdaptiveLayoutPolicy
import com.cloudtodo.android.ui.adaptive.PaneMode
import com.cloudtodo.android.ui.adaptive.rememberFoldState
import com.cloudtodo.android.ui.screens.FocusScreen
import com.cloudtodo.android.ui.screens.HabitScreen
import com.cloudtodo.android.ui.screens.LoginScreen
import com.cloudtodo.android.ui.screens.MainScreen
import com.cloudtodo.android.ui.screens.SettingsScreen
import com.cloudtodo.android.ui.screens.TaskDetailScreen
import com.cloudtodo.android.ui.theme.CloudTodoTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        val initialTaskId = intent.getStringExtra(com.cloudtodo.android.reminder.ReminderReceiver.Companion.EXTRA_TASK_ID)
        val initialOpenFocus = intent.getBooleanExtra(FocusTimerService.EXTRA_OPEN_FOCUS, false)
        setContent {
            val appearance by ServiceLocator.settings.appearance.collectAsState(initial = com.cloudtodo.android.data.prefs.AppearanceMode.SYSTEM)
            val fontScale by ServiceLocator.settings.fontScale.collectAsState(initial = 1f)
            CloudTodoTheme(appearance = appearance, fontScale = fontScale) {
                CloudTodoApp(initialTaskId = initialTaskId, initialOpenFocus = initialOpenFocus)
            }
        }
    }

    /** Android 13+ 动态申请通知权限（任务提醒） */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val launcher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** 从 Context 逐层解出 Activity（Compose 的 LocalContext 可能是 ContextWrapper） */
private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun CloudTodoApp(initialTaskId: String? = null, initialOpenFocus: Boolean = false) {
    val viewModel: MainViewModel = viewModel()
    val loginState by viewModel.loginState.collectAsState()

    when {
        loginState.checking -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        !loginState.loggedIn -> LoginScreen(state = loginState, viewModel = viewModel)

        else -> {
            val mainState by viewModel.mainState.collectAsState()
            val navController = rememberNavController()
            val selectedId by viewModel.selectedId.collectAsState()
            val detailTask by viewModel.detailTask.collectAsState()
            val detailSteps by viewModel.detailSteps.collectAsState()
            val detailAttachments by viewModel.detailAttachments.collectAsState()

            // 自适应：窗口宽度类 + 折叠铰链
            val activity = LocalContext.current.findActivity()
            val windowSizeClass = activity?.let { calculateWindowSizeClass(it) }
            val fold = rememberFoldState(activity)
            val layout = remember(windowSizeClass, fold) {
                AdaptiveLayoutPolicy.resolve(
                    windowSizeClass?.widthSizeClass ?: WindowWidthSizeClass.Compact,
                    fold,
                )
            }

            // 从通知点开：紧凑屏整屏打开详情，宽屏在右侧栏打开
            LaunchedEffect(initialTaskId) {
                if (!initialTaskId.isNullOrBlank()) {
                    viewModel.selectTask(initialTaskId)
                    if (layout.paneMode == PaneMode.Single) {
                        navController.navigate("detail/$initialTaskId")
                    }
                }
            }
            LaunchedEffect(initialOpenFocus) {
                if (initialOpenFocus) {
                    viewModel.setSection(AppSection.FOCUS)
                    if (layout.paneMode == PaneMode.Single) navController.navigate("focus")
                }
            }

            if (layout.paneMode == PaneMode.Single) {
                // 紧凑屏：单栏 + 整屏详情（原有行为）
                NavHost(navController = navController, startDestination = "main") {
                    composable("main") {
                        MainScreen(
                            state = mainState,
                            viewModel = viewModel,
                            onOpenTask = { id ->
                                viewModel.selectTask(id)
                                navController.navigate("detail/$id")
                            },
                            onLogout = { viewModel.logout() },
                            onOpenSettings = { navController.navigate("settings") },
                            onOpenFocus = {
                                viewModel.setSection(AppSection.FOCUS)
                                navController.navigate("focus")
                            },
                            onOpenHabits = {
                                viewModel.setSection(AppSection.HABITS)
                                navController.navigate("habits")
                            },
                        )
                    }
                    composable("focus") {
                        FocusScreen(
                            viewModel = viewModel,
                            onBack = {
                                viewModel.setSection(AppSection.TASKS)
                                navController.popBackStack()
                            },
                        )
                    }
                    composable("habits") {
                        HabitScreen(
                            viewModel = viewModel,
                            onBack = {
                                viewModel.setSection(AppSection.TASKS)
                                navController.popBackStack()
                            },
                        )
                    }
                    composable("settings") {
                        SettingsScreen(
                            state = mainState,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onLogout = { viewModel.logout() },
                        )
                    }
                    composable(
                        route = "detail/{taskId}",
                        arguments = listOf(navArgument("taskId") { type = NavType.StringType }),
                    ) {
                        TaskDetailScreen(
                            task = detailTask,
                            steps = detailSteps,
                            attachments = detailAttachments,
                            lists = mainState.lists,
                            tags = mainState.tags,
                            viewModel = viewModel,
                            onBack = {
                                viewModel.selectTask(null)
                                navController.popBackStack()
                            },
                            onStartFocus = { taskId ->
                                viewModel.startFocus("focus", taskId, false)
                                viewModel.setSection(AppSection.FOCUS)
                                navController.navigate("focus")
                            },
                        )
                    }
                }
            } else {
                // 宽屏（折叠屏展开 / 平板）：列表 | 详情 双栏（可选常驻导航栏）
                AdaptiveHome(
                    viewModel = viewModel,
                    layout = layout,
                    fold = fold,
                    onLogout = { viewModel.logout() },
                    onOpenSettings = { },
                )
            }
        }
    }
}
