package com.semanaflow.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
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
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                val current = this[WidgetStateKeys.OFFSET] ?: 0
                this[WidgetStateKeys.OFFSET] = if (reset) 0 else (current + delta).coerceIn(-52, 52)
                this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
            }
        }
        SemanaFlowWidget().update(context, glanceId)
    }
}

class ToggleModeAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                val current = this[WidgetStateKeys.MODE] ?: WidgetStateKeys.MODE_TODAY
                this[WidgetStateKeys.MODE] = if (current == WidgetStateKeys.MODE_TODAY) {
                    WidgetStateKeys.MODE_WEEK
                } else {
                    WidgetStateKeys.MODE_TODAY
                }
                this[WidgetStateKeys.OFFSET] = 0
                this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
            }
        }
        SemanaFlowWidget().update(context, glanceId)
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
            }
        }
        SemanaFlowWidget().update(context, glanceId)
    }
}
