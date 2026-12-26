package com.semanaflow.app.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.state.PreferencesGlanceStateDefinition

object WidgetRefreshHelper {
    suspend fun refreshAll(context: Context) {
        runCatching {
            val appContext = context.applicationContext
            val manager = GlanceAppWidgetManager(appContext)
            val stamp = System.currentTimeMillis()

            val mainIds = manager.getGlanceIds(SemanaFlowWidget::class.java)
            mainIds.forEach { glanceId ->
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[WidgetStateKeys.REFRESH_STAMP] = stamp
                    }
                }
            }
            SemanaFlowWidget().updateAll(appContext)

            val gridIds = manager.getGlanceIds(SemanaFlowWeekGridWidget::class.java)
            gridIds.forEach { glanceId ->
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[WidgetStateKeys.REFRESH_STAMP] = stamp
                    }
                }
            }
            SemanaFlowWeekGridWidget().updateAll(appContext)
        }
    }
}
