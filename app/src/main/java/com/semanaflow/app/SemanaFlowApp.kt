package com.semanaflow.app

import android.app.Application
import com.semanaflow.app.data.calendar.CalendarContractRepository
import com.semanaflow.app.data.local.AppDatabase
import com.semanaflow.app.data.local.AppPreferences
import com.semanaflow.app.data.repository.TaskRepository
import com.semanaflow.app.widget.WidgetRefreshHelper
import com.semanaflow.app.widget.WidgetSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SemanaFlowApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: AppDatabase
        private set

    lateinit var preferences: AppPreferences
        private set

    lateinit var calendarRepository: CalendarContractRepository
        private set

    lateinit var taskRepository: TaskRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        preferences = AppPreferences(this)
        calendarRepository = CalendarContractRepository(this)
        taskRepository = TaskRepository(
            taskDao = database.taskDao(),
            preferences = preferences,
            onTasksChanged = { WidgetRefreshHelper.refreshAll(this) }
        )

        WidgetSyncWorker.schedule(this)

        appScope.launch {
            preferences.getOrCreateMcpSettings()
            taskRepository.seedInitialTasksIfNeeded()
        }
    }
}
