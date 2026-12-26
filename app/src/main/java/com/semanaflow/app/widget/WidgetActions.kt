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

private enum class WidgetKind(val defaultMode: String) {
    MAIN(WidgetStateKeys.MODE_TODAY),
    WEEK_GRID(WidgetStateKeys.MODE_WEEK_GRID),
    COMBO(WidgetStateKeys.MODE_WEEK_COMBO)
}

private suspend fun resolveWidgetKind(context: Context, glanceId: GlanceId): WidgetKind {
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

private suspend fun updateWidgetByKind(context: Context, glanceId: GlanceId, kind: WidgetKind) {
    when (kind) {
        WidgetKind.COMBO -> SemanaFlowComboWidget().update(context, glanceId)
        WidgetKind.WEEK_GRID -> SemanaFlowWeekGridWidget().update(context, glanceId)
        WidgetKind.MAIN -> SemanaFlowWidget().update(context, glanceId)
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
        val kind = resolveWidgetKind(context, glanceId)
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                val current = this[WidgetStateKeys.OFFSET] ?: 0
                this[WidgetStateKeys.OFFSET] = if (reset) 0 else (current + delta).coerceIn(-52, 52)
                this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
            }
        }
        updateWidgetByKind(context, glanceId, kind)
    }
}

class ToggleModeAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val kind = resolveWidgetKind(context, glanceId)
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                val current = this[WidgetStateKeys.MODE] ?: kind.defaultMode
                this[WidgetStateKeys.MODE] = WidgetStateKeys.nextMode(current)
                this[WidgetStateKeys.OFFSET] = 0
                this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
            }
        }
        updateWidgetByKind(context, glanceId, kind)
    }
}

class CycleTaskFilterAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val kind = resolveWidgetKind(context, glanceId)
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

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val kind = resolveWidgetKind(context, glanceId)
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                this[WidgetStateKeys.REFRESH_STAMP] = System.currentTimeMillis()
            }
        }
        updateWidgetByKind(context, glanceId, kind)
    }
}
