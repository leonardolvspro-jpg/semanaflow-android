package com.semanaflow.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.semanaflow.app.ui.calendar.WeeklyCalendarScreen
import com.semanaflow.app.ui.mcp.McpSettingsScreen
import com.semanaflow.app.ui.tasks.TasksScreen
import com.semanaflow.app.ui.theme.SemanaFlowTheme

enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    CALENDAR(MainActivity.TAB_CALENDAR, "Semana", Icons.Rounded.CalendarViewWeek),
    TASKS(MainActivity.TAB_TASKS, "Tarefas", Icons.Rounded.Checklist),
    MCP(MainActivity.TAB_MCP, "IA / MCP", Icons.Rounded.AutoAwesome)
}

class MainActivity : ComponentActivity() {

    private var pendingTab by mutableStateOf<String?>(null)
    private var pendingNewTask by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntent(intent)

        setContent {
            SemanaFlowTheme {
                SemanaFlowRoot(
                    requestedTab = pendingTab,
                    requestedNewTask = pendingNewTask,
                    onRequestConsumed = {
                        pendingTab = null
                        pendingNewTask = false
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        val tab = intent?.getStringExtra(EXTRA_START_TAB)
        val openNewTask = intent?.getBooleanExtra(EXTRA_OPEN_NEW_TASK, false) ?: false
        if (tab != null) pendingTab = tab
        if (openNewTask) pendingNewTask = true
    }

    companion object {
        const val EXTRA_START_TAB = "extra_start_tab"
        const val EXTRA_OPEN_NEW_TASK = "extra_open_new_task"
        const val TAB_CALENDAR = "calendar"
        const val TAB_TASKS = "tasks"
        const val TAB_MCP = "mcp"
    }
}

@Composable
private fun SemanaFlowRoot(
    requestedTab: String?,
    requestedNewTask: Boolean,
    onRequestConsumed: () -> Unit
) {
    var currentTab by rememberSaveable { mutableStateOf(MainTab.CALENDAR) }
    var openNewTask by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(requestedTab, requestedNewTask) {
        if (requestedTab != null) {
            currentTab = MainTab.entries.firstOrNull { it.route == requestedTab } ?: MainTab.CALENDAR
        }
        if (requestedNewTask) {
            currentTab = MainTab.TASKS
            openNewTask = true
        }
        if (requestedTab != null || requestedNewTask) {
            onRequestConsumed()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                MainTab.CALENDAR -> WeeklyCalendarScreen()
                MainTab.TASKS -> TasksScreen(
                    openNewTaskRequest = openNewTask,
                    onNewTaskRequestConsumed = { openNewTask = false }
                )
                MainTab.MCP -> McpSettingsScreen()
            }
        }
    }
}
