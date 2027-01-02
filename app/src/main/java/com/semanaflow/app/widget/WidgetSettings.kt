package com.semanaflow.app.widget

import androidx.compose.ui.graphics.Color
import androidx.glance.unit.ColorProvider
import androidx.glance.color.ColorProvider as DayNightColorProvider
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

enum class WidgetHeaderColor(
    val key: String,
    val label: String,
    val dayHex: Long,
    val nightHex: Long
) {
    SLATE("slate", "Cinza Azulado", 0xFF5E7B8C, 0xFF334E5E),
    INDIGO("indigo", "Índigo", 0xFF4F46E5, 0xFF312E81),
    TEAL("teal", "Turquesa", 0xFF0D9488, 0xFF115E59),
    FOREST("forest", "Verde", 0xFF15803D, 0xFF14532D),
    GRAPHITE("graphite", "Grafite", 0xFF334155, 0xFF1E293B),
    ROSE("rose", "Vinho", 0xFFBE123C, 0xFF881337);

    companion object {
        fun fromKey(key: String?): WidgetHeaderColor =
            entries.firstOrNull { it.key == key } ?: SLATE
    }
}

enum class WidgetThemeMode(
    val key: String,
    val label: String
) {
    SYSTEM("system", "Sistema"),
    LIGHT("light", "Claro"),
    DARK("dark", "Escuro");

    companion object {
        fun fromKey(key: String?): WidgetThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class WidgetFontScale(
    val key: String,
    val label: String,
    val weekdaySp: Float,
    val dayNumberSp: Float,
    val pillSp: Float,
    val monthPillSp: Float
) {
    COMPACT("compact", "Pequena", 8.5f, 11f, 8f, 7f),
    NORMAL("normal", "Normal", 9.5f, 12f, 9f, 7.5f),
    LARGE("large", "Grande", 10.5f, 13.5f, 10f, 8.5f);

    companion object {
        fun fromKey(key: String?): WidgetFontScale =
            entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

data class WidgetSettings(
    val mode: String = WidgetStateKeys.MODE_WEEK_GRID,
    val prevMode: String = WidgetStateKeys.MODE_WEEK_GRID,
    val headerColor: WidgetHeaderColor = WidgetHeaderColor.SLATE,
    val themeMode: WidgetThemeMode = WidgetThemeMode.SYSTEM,
    val startOnSunday: Boolean = false,
    val showWeekends: Boolean = true,
    val gridRows: Int = 5,
    val monthEventRows: Int = 2,
    val showHorizontalLines: Boolean = true,
    val showVerticalLines: Boolean = true,
    val showTasksInGrid: Boolean = true,
    val fontScale: WidgetFontScale = WidgetFontScale.NORMAL
) {
    fun effectiveWeekStartDay(): DayOfWeek =
        if (showWeekends && startOnSunday) DayOfWeek.SUNDAY else DayOfWeek.MONDAY

    fun visibleDayCount(): Int = if (showWeekends) 7 else 5
}

internal data class ResolvedWidgetPalette(
    val headerBg: ColorProvider,
    val surfaceBg: ColorProvider,
    val headerSubtleBg: ColorProvider,
    val tasksHeaderBg: ColorProvider,
    val lineColor: ColorProvider,
    val textPrimary: ColorProvider,
    val textSecondary: ColorProvider,
    val textMuted: ColorProvider,
    val todayWeekday: ColorProvider,
    val todayNumberText: ColorProvider,
    val holidayRed: ColorProvider,
    val overflowBg: ColorProvider,
    val completedTaskBg: ColorProvider,
    val completedTaskText: ColorProvider,
    val accentBg: ColorProvider,
    val filterBg: ColorProvider,
    val filterText: ColorProvider
)

private fun themedColor(mode: WidgetThemeMode, day: Color, night: Color): ColorProvider = when (mode) {
    WidgetThemeMode.LIGHT -> DayNightColorProvider(day = day, night = day)
    WidgetThemeMode.DARK -> DayNightColorProvider(day = night, night = night)
    WidgetThemeMode.SYSTEM -> DayNightColorProvider(day = day, night = night)
}

internal fun resolvePalette(settings: WidgetSettings): ResolvedWidgetPalette {
    val t = settings.themeMode
    val header = settings.headerColor
    return ResolvedWidgetPalette(
        headerBg = themedColor(t, Color(header.dayHex), Color(header.nightHex)),
        surfaceBg = themedColor(t, Color(0xFFFFFFFF), Color(0xFF161C27)),
        headerSubtleBg = themedColor(t, Color(0xFF475569), Color(0xFF263142)),
        tasksHeaderBg = themedColor(t, Color(0xFFF1F5F9), Color(0xFF1E2636)),
        lineColor = themedColor(t, Color(0xFF94A3B8), Color(0xFF334155)),
        textPrimary = themedColor(t, Color(0xFF0F172A), Color(0xFFF1F5F9)),
        textSecondary = themedColor(t, Color(0xFF475569), Color(0xFF94A3B8)),
        textMuted = themedColor(t, Color(0xFF94A3B8), Color(0xFF64748B)),
        todayWeekday = themedColor(t, Color(0xFF2563EB), Color(0xFF60A5FA)),
        todayNumberText = themedColor(t, Color(0xFF0F172A), Color(0xFFFFFFFF)),
        holidayRed = themedColor(t, Color(0xFFDC2626), Color(0xFFF87171)),
        overflowBg = themedColor(t, Color(0xFFE2E8F0), Color(0xFF2D3748)),
        completedTaskBg = themedColor(t, Color(0xFFCBD5E1), Color(0xFF334155)),
        completedTaskText = themedColor(t, Color(0xFF475569), Color(0xFF94A3B8)),
        accentBg = themedColor(t, Color(header.dayHex), Color(header.dayHex)),
        filterBg = themedColor(t, Color(0xFFE0E7FF), Color(0xFF2B2F55)),
        filterText = themedColor(t, Color(0xFF3730A3), Color(0xFFA5B4FC))
    )
}

internal fun computeVisibleWeekDays(
    weekStart: LocalDate,
    showWeekends: Boolean
): List<LocalDate> {
    val count = if (showWeekends) 7 else 5
    return (0L until count.toLong()).map { weekStart.plusDays(it) }
}

internal fun computeWeekStart(
    referenceDate: LocalDate,
    weekOffset: Int,
    startOnSunday: Boolean,
    showWeekends: Boolean
): LocalDate {
    val startDay = if (showWeekends && startOnSunday) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
    return referenceDate.plusWeeks(weekOffset.toLong())
        .with(TemporalAdjusters.previousOrSame(startDay))
}

internal fun computeMonthWeeks(
    yearMonth: YearMonth,
    startOnSunday: Boolean,
    showWeekends: Boolean
): List<List<LocalDate>> {
    val firstDay = yearMonth.atDay(1)
    val lastDay = yearMonth.atEndOfMonth()
    val startDay = if (showWeekends && startOnSunday) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
    val gridStart = firstDay.with(TemporalAdjusters.previousOrSame(startDay))

    val weeks = mutableListOf<List<LocalDate>>()
    var cursor = gridStart
    while (!cursor.isAfter(lastDay) || weeks.isEmpty()) {
        val fullWeek = (0L..6L).map { cursor.plusDays(it) }
        val visibleWeek = if (showWeekends) fullWeek else fullWeek.take(5)
        // Skip trailing/leading all-outside weekend-only edge weeks when weekends hidden
        if (visibleWeek.any { it.month == yearMonth.month } || weeks.isEmpty()) {
            weeks += visibleWeek
        }
        cursor = cursor.plusWeeks(1)
        if (weeks.size >= 6) break
    }
    return weeks
}
