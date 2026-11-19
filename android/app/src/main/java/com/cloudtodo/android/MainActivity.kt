package com.cloudtodo.android

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.cloudtodo.android.ui.LoginUiState
import com.cloudtodo.android.ui.MainViewModel
import com.cloudtodo.android.ui.screens.LoginScreen
import com.cloudtodo.android.ui.screens.MainScreen
import com.cloudtodo.android.ui.screens.TaskDetailScreen
import com.cloudtodo.android.ui.theme.CloudTodoTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        val initialTaskId = intent.getStringExtra(com.cloudtodo.android.reminder.ReminderReceiver.Companion.EXTRA_TASK_ID)
        setContent {
            CloudTodoTheme {
                CloudTodoApp(initialTaskId = initialTaskId)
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

@Composable
fun CloudTodoApp(initialTaskId: String? = null) {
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

            // 从通知点开：直接进入任务详情
            LaunchedEffect(initialTaskId) {
                if (!initialTaskId.isNullOrBlank()) {
                    viewModel.selectTask(initialTaskId)
                    navController.navigate("detail/$initialTaskId")
                }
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
                        viewModel = viewModel,
                        onBack = {
                            viewModel.selectTask(null)
                            navController.popBackStack()
                        },
                    )
                }
            }
        }
    }
}
