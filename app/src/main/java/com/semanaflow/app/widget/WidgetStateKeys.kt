package com.semanaflow.app.widget

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

object WidgetStateKeys {
    val MODE = stringPreferencesKey("widget_mode") // "today" | "week" | "week_grid"
    val OFFSET = intPreferencesKey("widget_offset") // day offset in today mode, week offset in week/grid modes
    val REFRESH_STAMP = longPreferencesKey("widget_refresh_stamp")

    const val MODE_TODAY = "today"
    const val MODE_WEEK = "week"
    const val MODE_WEEK_GRID = "week_grid"

    fun nextMode(current: String): String = when (current) {
        MODE_TODAY -> MODE_WEEK
        MODE_WEEK -> MODE_WEEK_GRID
        MODE_WEEK_GRID -> MODE_TODAY
        else -> MODE_WEEK_GRID
    }

    fun isWeekMode(mode: String): Boolean = mode == MODE_WEEK || mode == MODE_WEEK_GRID
}
