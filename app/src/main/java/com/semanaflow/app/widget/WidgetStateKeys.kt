package com.semanaflow.app.widget

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

object WidgetStateKeys {
    val MODE = stringPreferencesKey("widget_mode") // "today" | "week" | "week_grid" | "week_combo"
    val OFFSET = intPreferencesKey("widget_offset") // day offset in today mode, week offset in week/grid/combo modes
    val TASK_FILTER = stringPreferencesKey("widget_task_filter") // "all" | "today" | "week"
    val REFRESH_STAMP = longPreferencesKey("widget_refresh_stamp")

    const val MODE_TODAY = "today"
    const val MODE_WEEK = "week"
    const val MODE_WEEK_GRID = "week_grid"
    const val MODE_WEEK_COMBO = "week_combo"

    const val TASK_FILTER_ALL = "all"
    const val TASK_FILTER_TODAY = "today"
    const val TASK_FILTER_WEEK = "week"

    fun nextMode(current: String): String = when (current) {
        MODE_TODAY -> MODE_WEEK
        MODE_WEEK -> MODE_WEEK_GRID
        MODE_WEEK_GRID -> MODE_WEEK_COMBO
        MODE_WEEK_COMBO -> MODE_TODAY
        else -> MODE_WEEK_GRID
    }

    fun isWeekMode(mode: String): Boolean =
        mode == MODE_WEEK || mode == MODE_WEEK_GRID || mode == MODE_WEEK_COMBO

    fun nextTaskFilter(current: String): String = when (current) {
        TASK_FILTER_ALL -> TASK_FILTER_TODAY
        TASK_FILTER_TODAY -> TASK_FILTER_WEEK
        TASK_FILTER_WEEK -> TASK_FILTER_ALL
        else -> TASK_FILTER_ALL
    }

    fun taskFilterLabel(filter: String): String = when (filter) {
        TASK_FILTER_TODAY -> "Hoje"
        TASK_FILTER_WEEK -> "Semana"
        else -> "Todas"
    }
}
