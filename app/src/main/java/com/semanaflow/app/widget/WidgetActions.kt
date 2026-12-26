package com.semanaflow.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.semanaflow.app.SemanaFlowApp

object WidgetActionParams {
    val TASK_ID = ActionParameters.Key<Long>("task_id")
    val TARGET_COMPLETED = ActionParameters.Key<Boolean>("target_completed")
    val OFFSET_DELTA = ActionParameters.Key<Int>("offset_delta")
    val RESET_OFFSET = ActionParameters.Key<Boolean>("reset_offset")
}

private suspend fun resolveWidgetTarget(context: Context, glanceId: GlanceId): Pair<Boolean, String> {
    val manager = GlanceAppWidgetManager(context.applicationContext)
    val isGridWidget = runCatching {
        manager.getGlanceIds(SemanaFlowWeekGridWidget::class.java).contains(glanceId)
    }.getOrDefault(false)
    val defaultMode = if (isGridWidget) WidgetStateKeys.MODE_WEEK_GRID else WidgetStateKeys.MODE_TODAY
    return isGridWidget to defaultMode
}

private suspend fun updateWidgetByKind(context: Context, glanceId: GlanceId, isGridWidget: Boolean) {
    if (isGridWidget) {
        SemanaFlowWeekGridWidget().update(context, glanceId)
    } else {
        SemanaFlowWidget().update(context, glanceId)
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

class ShiftOffsetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val delta = parameters[WidgetActionParams.OFFSET_DELTA] ?: 0
        val reset = parameters[WidgetActionParams.RESET_OFFSET] ?: false
        val (isGridWidget, _) = resolveWidgetTarget(context, glanceId)
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                val current = this[WidgetStateKeys.OFFSET] ?: 0
                this[WidgetStateKeys.OFFSET] = if (reset) 0 else (current + delta).coerceIn(-52, 52)
                this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
            }
        }
        updateWidgetByKind(context, glanceId, isGridWidget)
    }
}

class ToggleModeAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val (isGridWidget, defaultMode) = resolveWidgetTarget(context, glanceId)
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                val current = this[WidgetStateKeys.MODE] ?: defaultMode
                this[WidgetStateKeys.MODE] = WidgetStateKeys.nextMode(current)
                this[WidgetStateKeys.OFFSET] = 0
                this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
            }
        }
        updateWidgetByKind(context, glanceId, isGridWidget)
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val (isGridWidget, _) = resolveWidgetTarget(context, glanceId)
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
            }
        }
        updateWidgetByKind(context, glanceId, isGridWidget)
    }
}
