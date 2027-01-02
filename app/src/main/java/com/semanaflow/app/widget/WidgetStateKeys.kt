package com.semanaflow.app.widget

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

object WidgetStateKeys {
    val MODE = stringPreferencesKey("widget_mode") // "today" | "week" | "week_grid" | "week_combo" | "month_grid" | "tasks_only"
    val PREV_MODE = stringPreferencesKey("widget_prev_mode") // mode to return to when exiting tasks_only
    val OFFSET = intPreferencesKey("widget_offset") // day / week / month offset depending on mode
    val TASK_FILTER = stringPreferencesKey("widget_task_filter") // "all" | "today" | "week"
    val REFRESH_STAMP = longPreferencesKey("widget_refresh_stamp")

    // Per-widget visual & layout settings
    val HEADER_COLOR = stringPreferencesKey("widget_header_color")
    val THEME_MODE = stringPreferencesKey("widget_theme_mode")
    val START_ON_SUNDAY = booleanPreferencesKey("widget_start_on_sunday")
    val SHOW_WEEKENDS = booleanPreferencesKey("widget_show_weekends")
    val GRID_ROWS = intPreferencesKey("widget_grid_rows")
    val MONTH_EVENT_ROWS = intPreferencesKey("widget_month_event_rows")
    val SHOW_HORIZONTAL_LINES = booleanPreferencesKey("widget_show_horizontal_lines")
    val SHOW_VERTICAL_LINES = booleanPreferencesKey("widget_show_vertical_lines")
    val SHOW_TASKS_IN_GRID = booleanPreferencesKey("widget_show_tasks_in_grid")
    val FONT_SCALE = stringPreferencesKey("widget_font_scale")

    const val MODE_TODAY = "today"
    const val MODE_WEEK = "week"
    const val MODE_WEEK_GRID = "week_grid"
    const val MODE_WEEK_COMBO = "week_combo"
    const val MODE_MONTH_GRID = "month_grid"
    const val MODE_TASKS_ONLY = "tasks_only"

    const val TASK_FILTER_ALL = "all"
    const val TASK_FILTER_TODAY = "today"
    const val TASK_FILTER_WEEK = "week"

    fun nextMode(current: String): String = when (current) {
        MODE_TODAY -> MODE_WEEK
        MODE_WEEK -> MODE_WEEK_GRID
        MODE_WEEK_GRID -> MODE_MONTH_GRID
        MODE_MONTH_GRID -> MODE_WEEK_COMBO
        MODE_WEEK_COMBO -> MODE_TODAY
        MODE_TASKS_ONLY -> MODE_WEEK_GRID
        else -> MODE_WEEK_GRID
    }

    fun isWeekMode(mode: String): Boolean =
        mode == MODE_WEEK || mode == MODE_WEEK_GRID || mode == MODE_WEEK_COMBO

    fun isMonthMode(mode: String): Boolean = mode == MODE_MONTH_GRID

    fun isCalendarGridMode(mode: String): Boolean =
        mode == MODE_WEEK_GRID || mode == MODE_WEEK_COMBO || mode == MODE_MONTH_GRID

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

    fun readSettings(prefs: Preferences, defaultMode: String): WidgetSettings {
        val rawMode = prefs[MODE] ?: defaultMode
        val rawPrevMode = prefs[PREV_MODE] ?: defaultMode.takeIf { it != MODE_TASKS_ONLY } ?: MODE_WEEK_GRID
        return WidgetSettings(
            mode = rawMode,
            prevMode = if (rawPrevMode == MODE_TASKS_ONLY) MODE_WEEK_GRID else rawPrevMode,
            headerColor = WidgetHeaderColor.fromKey(prefs[HEADER_COLOR]),
            themeMode = WidgetThemeMode.fromKey(prefs[THEME_MODE]),
            startOnSunday = prefs[START_ON_SUNDAY] ?: false,
            showWeekends = prefs[SHOW_WEEKENDS] ?: true,
            gridRows = (prefs[GRID_ROWS] ?: if (rawMode == MODE_WEEK_COMBO) 3 else 5).coerceIn(2, 6),
            monthEventRows = (prefs[MONTH_EVENT_ROWS] ?: 2).coerceIn(1, 3),
            showHorizontalLines = prefs[SHOW_HORIZONTAL_LINES] ?: true,
            showVerticalLines = prefs[SHOW_VERTICAL_LINES] ?: true,
            showTasksInGrid = prefs[SHOW_TASKS_IN_GRID] ?: (rawMode != MODE_WEEK_COMBO),
            fontScale = WidgetFontScale.fromKey(prefs[FONT_SCALE])
        )
    }

    fun writeSettings(prefs: MutablePreferences, settings: WidgetSettings) {
        val safeMode = settings.mode
        prefs[MODE] = safeMode
        if (safeMode != MODE_TASKS_ONLY) {
            prefs[PREV_MODE] = safeMode
        }
        prefs[OFFSET] = 0
        prefs[HEADER_COLOR] = settings.headerColor.key
        prefs[THEME_MODE] = settings.themeMode.key
        prefs[START_ON_SUNDAY] = settings.startOnSunday
        prefs[SHOW_WEEKENDS] = settings.showWeekends
        prefs[GRID_ROWS] = settings.gridRows.coerceIn(2, 6)
        prefs[MONTH_EVENT_ROWS] = settings.monthEventRows.coerceIn(1, 3)
        prefs[SHOW_HORIZONTAL_LINES] = settings.showHorizontalLines
        prefs[SHOW_VERTICAL_LINES] = settings.showVerticalLines
        prefs[SHOW_TASKS_IN_GRID] = settings.showTasksInGrid
        prefs[FONT_SCALE] = settings.fontScale.key
        prefs[REFRESH_STAMP] = System.currentTimeMillis()
    }
}
