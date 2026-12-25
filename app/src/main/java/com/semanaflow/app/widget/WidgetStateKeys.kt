package com.semanaflow.app.widget

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

object WidgetStateKeys {
    val MODE = stringPreferencesKey("widget_mode") // "today" | "week"
    val OFFSET = intPreferencesKey("widget_offset") // day offset in today mode, week offset in week mode
    val REFRESH_STAMP = longPreferencesKey("widget_refresh_stamp")

    const val MODE_TODAY = "today"
    const val MODE_WEEK = "week"
}
