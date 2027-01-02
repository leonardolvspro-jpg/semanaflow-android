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

            listOf(
                SemanaFlowWidget::class.java to SemanaFlowWidget(),
                SemanaFlowWeekGridWidget::class.java to SemanaFlowWeekGridWidget(),
                SemanaFlowComboWidget::class.java to SemanaFlowComboWidget()
            ).forEach { (clazz, widget) ->
                val ids = manager.getGlanceIds(clazz)
                ids.forEach { glanceId ->
                    updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                        prefs.toMutablePreferences().apply {
                            this[WidgetStateKeys.REFRESH_STAMP] = stamp
                        }
                    }
                }
                widget.updateAll(appContext)
            }
        }
    }
}
