package com.cloudtodo.android

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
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
import androidx.navigation.compose.currentBackStackEntryAsState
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
import kotlinx.coroutines.flow.MutableStateFlow

/** 默认无待消费的导航请求；仅在预览/测试等直接调用 CloudTodoApp 时使用。 */
private val NoOpenFocusRequest = MutableStateFlow(0)

class MainActivity : ComponentActivity() {

    /** 点通知打开专注页：用自增计数承载，onCreate 与 onNewIntent 都能触发一次性导航。 */
    private val openFocusRequests = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        val initialTaskId = intent.getStringExtra(com.cloudtodo.android.reminder.ReminderReceiver.Companion.EXTRA_TASK_ID)
        if (intent.getBooleanExtra(FocusTimerService.EXTRA_OPEN_FOCUS, false)) {
            openFocusRequests.value += 1
        }
        setContent {
            val appearance by ServiceLocator.settings.appearance.collectAsState(initial = com.cloudtodo.android.data.prefs.AppearanceMode.SYSTEM)
            val fontScale by ServiceLocator.settings.fontScale.collectAsState(initial = 1f)
            CloudTodoTheme(appearance = appearance, fontScale = fontScale) {
                CloudTodoApp(initialTaskId = initialTaskId, openFocusRequests = openFocusRequests)
            }
        }
    }

    /**
     * 通知栏 intent 带的是 SINGLE_TOP|CLEAR_TOP：Activity 已在前台时系统只走这里，
     * 不重写该方法会导致「点通知打不开专注页」。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(FocusTimerService.EXTRA_OPEN_FOCUS, false)) {
            openFocusRequests.value += 1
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
fun CloudTodoApp(
    initialTaskId: String? = null,
    openFocusRequests: MutableStateFlow<Int> = NoOpenFocusRequest,
) {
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
            // 点通知打开专注页：计数自增触发一次，消费后归零，避免下次登录重复跳转
            val openFocusCount by openFocusRequests.collectAsState()
            LaunchedEffect(openFocusCount) {
                if (openFocusCount > 0) {
                    viewModel.setSection(AppSection.FOCUS)
                    if (layout.paneMode == PaneMode.Single) navController.navigate("focus")
                    openFocusRequests.value = 0
                }
            }

            if (layout.paneMode == PaneMode.Single) {
                // 紧凑屏：单栏 + 整屏详情（原有行为）
                // 系统返回键只 pop 导航栈、不会回调 FocusScreen/HabitScreen 的 onBack，
                // 因此这里按当前路由把分区同步回任务，避免抽屉高亮残留 / 切到宽屏后又落回专注页。
                val currentEntry by navController.currentBackStackEntryAsState()
                LaunchedEffect(currentEntry?.destination?.route) {
                    if (currentEntry?.destination?.route == "main") viewModel.setSection(AppSection.TASKS)
                }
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
