package com.semanaflow.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.semanaflow.app.SemanaFlowApp
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object WidgetActionParams {
    val TASK_ID = ActionParameters.Key<Long>("task_id")
    val TARGET_COMPLETED = ActionParameters.Key<Boolean>("target_completed")
    val OFFSET_DELTA = ActionParameters.Key<Int>("offset_delta")
    val RESET_OFFSET = ActionParameters.Key<Boolean>("reset_offset")
    val WIDGET_KIND = ActionParameters.Key<String>("widget_kind")
}

internal enum class WidgetKind(val key: String, val defaultMode: String) {
    MAIN("main", WidgetStateKeys.MODE_TODAY),
    WEEK_GRID("week_grid", WidgetStateKeys.MODE_WEEK_GRID),
    COMBO("combo", WidgetStateKeys.MODE_WEEK_COMBO);

    companion object {
        fun fromKey(key: String?): WidgetKind? = entries.firstOrNull { it.key == key }
    }
}

private val widgetActionMutex = Mutex()

internal suspend fun resolveWidgetKind(
    context: Context,
    glanceId: GlanceId,
    explicitKindKey: String? = null
): WidgetKind {
    WidgetKind.fromKey(explicitKindKey)?.let { return it }

    val manager = GlanceAppWidgetManager(context.applicationContext)
    val isCombo = runCatching {
        manager.getGlanceIds(SemanaFlowComboWidget::class.java).contains(glanceId)
    }.getOrDefault(false)
    if (isCombo) return WidgetKind.COMBO

    val isGrid = runCatching {
        manager.getGlanceIds(SemanaFlowWeekGridWidget::class.java).contains(glanceId)
    }.getOrDefault(false)
    return if (isGrid) WidgetKind.WEEK_GRID else WidgetKind.MAIN
}

internal suspend fun updateWidgetByKind(context: Context, glanceId: GlanceId, kind: WidgetKind) {
    when (kind) {
        WidgetKind.COMBO -> SemanaFlowComboWidget().update(context, glanceId)
        WidgetKind.WEEK_GRID -> SemanaFlowWeekGridWidget().update(context, glanceId)
        WidgetKind.MAIN -> SemanaFlowWidget().update(context, glanceId)
    }
}

private suspend fun shiftPeriodOffset(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
    delta: Int,
    reset: Boolean
) {
    widgetActionMutex.withLock {
        val kind = resolveWidgetKind(context, glanceId, parameters[WidgetActionParams.WIDGET_KIND])
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                val current = this[WidgetStateKeys.OFFSET] ?: 0
                this[WidgetStateKeys.OFFSET] = if (reset) 0 else (current + delta).coerceIn(-120, 120)
                this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
            }
        }
        updateWidgetByKind(context, glanceId, kind)
    }
}

class PrevPeriodAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        shiftPeriodOffset(context, glanceId, parameters, delta = -1, reset = false)
    }
}

class NextPeriodAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        shiftPeriodOffset(context, glanceId, parameters, delta = 1, reset = false)
    }
}

class ResetPeriodAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        shiftPeriodOffset(context, glanceId, parameters, delta = 0, reset = true)
    }
}

class ShiftOffsetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val delta = parameters[WidgetActionParams.OFFSET_DELTA] ?: 0
        val reset = parameters[WidgetActionParams.RESET_OFFSET] ?: false
        shiftPeriodOffset(context, glanceId, parameters, delta = delta, reset = reset)
    }
}

class ToggleTasksViewAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        widgetActionMutex.withLock {
            val kind = resolveWidgetKind(context, glanceId, parameters[WidgetActionParams.WIDGET_KIND])
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    val current = this[WidgetStateKeys.MODE] ?: kind.defaultMode
                    if (current == WidgetStateKeys.MODE_TASKS_ONLY) {
                        val restore = this[WidgetStateKeys.PREV_MODE]
                            ?.takeIf { it != WidgetStateKeys.MODE_TASKS_ONLY }
                            ?: kind.defaultMode
                        this[WidgetStateKeys.MODE] = restore
                    } else {
                        this[WidgetStateKeys.PREV_MODE] = current
                        this[WidgetStateKeys.MODE] = WidgetStateKeys.MODE_TASKS_ONLY
                    }
                    this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
                }
            }
            updateWidgetByKind(context, glanceId, kind)
        }
    }
}

class ToggleTaskCompletedAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val taskId = parameters[WidgetActionParams.TASK_ID] ?: return
        val targetCompleted = parameters[WidgetActionParams.TARGET_COMPLETED] ?: true
        val app = context.applicationContext as SemanaFlowApp
        app.taskRepository.setCompleted(taskId, targetCompleted)
        // TaskRepository already invokes WidgetRefreshHelper.refreshAll(context)
    }
}

class ToggleModeAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        widgetActionMutex.withLock {
            val kind = resolveWidgetKind(context, glanceId, parameters[WidgetActionParams.WIDGET_KIND])
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    val current = this[WidgetStateKeys.MODE] ?: kind.defaultMode
                    val next = WidgetStateKeys.nextMode(current)
                    if (current != WidgetStateKeys.MODE_TASKS_ONLY) {
                        this[WidgetStateKeys.PREV_MODE] = current
                    }
                    this[WidgetStateKeys.MODE] = next
                    this[WidgetStateKeys.OFFSET] = 0
                    this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
                }
            }
            updateWidgetByKind(context, glanceId, kind)
        }
    }
}

class CycleTaskFilterAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        widgetActionMutex.withLock {
            val kind = resolveWidgetKind(context, glanceId, parameters[WidgetActionParams.WIDGET_KIND])
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    val current = this[WidgetStateKeys.TASK_FILTER] ?: WidgetStateKeys.TASK_FILTER_ALL
                    this[WidgetStateKeys.TASK_FILTER] = WidgetStateKeys.nextTaskFilter(current)
                    this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
                }
            }
            updateWidgetByKind(context, glanceId, kind)
        }
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        widgetActionMutex.withLock {
            val kind = resolveWidgetKind(context, glanceId, parameters[WidgetActionParams.WIDGET_KIND])
            updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
                }
            }
            updateWidgetByKind(context, glanceId, kind)
        }
    }
}
