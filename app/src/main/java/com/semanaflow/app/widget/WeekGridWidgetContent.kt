package com.semanaflow.app.widget

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import com.semanaflow.app.R
import com.semanaflow.app.data.model.CalendarEvent
import com.semanaflow.app.data.model.TaskEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val GridSurface = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF161C27))
private val GridLineColor = ColorProvider(day = Color(0xFF94A3B8), night = Color(0xFF334155))
private val GridTextPrimary = ColorProvider(day = Color(0xFF0F172A), night = Color(0xFFF1F5F9))
private val GridTextSecondary = ColorProvider(day = Color(0xFF475569), night = Color(0xFF94A3B8))
private val GridHeaderText = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFFFFFFFF))
private val GridTodayWeekday = ColorProvider(day = Color(0xFF8AB4F8), night = Color(0xFF60A5FA))
private val GridTodayNumberText = ColorProvider(day = Color(0xFF0F172A), night = Color(0xFFFFFFFF))
private val GridHolidayRed = ColorProvider(day = Color(0xFFFF1717), night = Color(0xFFF87171))
private val CompletedTaskBg = ColorProvider(day = Color(0xFFCBD5E1), night = Color(0xFF334155))
private val CompletedTaskText = ColorProvider(day = Color(0xFF475569), night = Color(0xFF94A3B8))
private val WhiteText = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFFFFFFFF))
private val DarkText = ColorProvider(day = Color(0xFF0F172A), night = Color(0xFF0F172A))

private const val MAX_VISIBLE_ITEMS_PER_DAY = 5

internal data class WeekGridItem(
    val title: String,
    val colorInt: Int,
    val isTask: Boolean,
    val isCompleted: Boolean = false
)

internal fun formatWeekGridRange(
    weekStart: LocalDate,
    weekEnd: LocalDate,
    locale: Locale = Locale("pt", "BR")
): String {
    return if (weekStart.month == weekEnd.month) {
        val monthName = weekEnd.format(DateTimeFormatter.ofPattern("MMMM", locale)).lowercase(locale)
        "${weekStart.dayOfMonth} – ${weekEnd.dayOfMonth} de $monthName"
    } else {
        val shortMonth = DateTimeFormatter.ofPattern("MMM", locale)
        val startM = weekStart.format(shortMonth).trimEnd('.').lowercase(locale)
        val endM = weekEnd.format(shortMonth).trimEnd('.').lowercase(locale)
        "${weekStart.dayOfMonth} $startM – ${weekEnd.dayOfMonth} $endM"
    }
}

internal fun weekdayAbbrevPt(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.MONDAY -> "SEG."
    DayOfWeek.TUESDAY -> "TER."
    DayOfWeek.WEDNESDAY -> "QUA."
    DayOfWeek.THURSDAY -> "QUI."
    DayOfWeek.FRIDAY -> "SEX."
    DayOfWeek.SATURDAY -> "SÁB."
    DayOfWeek.SUNDAY -> "DOM."
}

internal fun isRedDay(day: LocalDate, dayEvents: List<CalendarEvent>): Boolean {
    if (day.dayOfWeek == DayOfWeek.SUNDAY) return true
    return dayEvents.any { event ->
        val calName = event.calendarName.lowercase(Locale.ROOT)
        event.allDay && (calName.contains("feriado") || calName.contains("holiday"))
    }
}

internal fun isDarkColor(colorInt: Int): Boolean {
    val r = ((colorInt shr 16) and 0xFF) / 255.0
    val g = ((colorInt shr 8) and 0xFF) / 255.0
    val b = (colorInt and 0xFF) / 255.0
    val luminance = 0.299 * r + 0.587 * g + 0.114 * b
    return luminance < 0.62
}

internal fun opaqueColor(colorInt: Int): Color = Color(colorInt or 0xFF000000.toInt())

internal fun buildDayGridItems(
    dayEvents: List<CalendarEvent>,
    dayTasks: List<TaskEntity>
): List<WeekGridItem> {
    val eventItems = dayEvents.map { event ->
        WeekGridItem(
            title = event.title.ifBlank { "(Sem título)" },
            colorInt = if (event.colorInt == 0) 0xFF0B8043.toInt() else event.colorInt,
            isTask = false
        )
    }
    val taskItems = dayTasks.map { task ->
        WeekGridItem(
            title = task.title.ifBlank { "Tarefa" },
            colorInt = task.priority.colorHex.toInt(),
            isTask = true,
            isCompleted = task.isCompleted
        )
    }
    return eventItems + taskItems
}

@Composable
internal fun WeekGridWidgetContent(
    snapshot: WidgetSnapshot,
    openCalendarIntent: Intent,
    openTasksIntent: Intent,
    locale: Locale
) {
    val days = (0L..6L).map { snapshot.weekStart.plusDays(it) }
    val rangeTitle = formatWeekGridRange(snapshot.weekStart, snapshot.weekEnd, locale)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GridSurface)
            .cornerRadius(20.dp)
    ) {
        // Slate header bar matching the reference design
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(38.dp)
                .background(ImageProvider(R.drawable.widget_grid_header_bg))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left button: cycle widget mode (Grade -> Hoje -> Semana -> Grade)
            Box(
                modifier = GlanceModifier
                    .size(34.dp)
                    .clickable(actionRunCallback<ToggleModeAction>()),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_settings),
                    contentDescription = "Alternar modo do widget",
                    modifier = GlanceModifier.size(20.dp)
                )
            }

            // Center navigation: <   21 – 27 de dezembro   >
            Row(
                modifier = GlanceModifier.defaultWeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = GlanceModifier
                        .size(28.dp)
                        .clickable(
                            actionRunCallback<ShiftOffsetAction>(
                                actionParametersOf(WidgetActionParams.OFFSET_DELTA to -1)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_chevron_left),
                        contentDescription = "Semana anterior",
                        modifier = GlanceModifier.size(18.dp)
                    )
                }

                Box(
                    modifier = GlanceModifier
                        .padding(horizontal = 4.dp)
                        .clickable(
                            actionRunCallback<ShiftOffsetAction>(
                                actionParametersOf(WidgetActionParams.RESET_OFFSET to true)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = rangeTitle,
                        style = TextStyle(
                            color = GridHeaderText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 1
                    )
                }

                Box(
                    modifier = GlanceModifier
                        .size(28.dp)
                        .clickable(
                            actionRunCallback<ShiftOffsetAction>(
                                actionParametersOf(WidgetActionParams.OFFSET_DELTA to 1)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_chevron_right),
                        contentDescription = "Próxima semana",
                        modifier = GlanceModifier.size(18.dp)
                    )
                }
            }

            // Right button: open calendar tab in SemanaFlow
            Box(
                modifier = GlanceModifier
                    .size(34.dp)
                    .clickable(actionStartActivity(openCalendarIntent)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_calendar),
                    contentDescription = "Abrir agenda",
                    modifier = GlanceModifier.size(20.dp)
                )
            }
        }

        // Weekday header row (SEG. .. DOM.)
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(GridSurface)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            days.forEach { day ->
                val isToday = day == snapshot.today
                Box(
                    modifier = GlanceModifier.defaultWeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = weekdayAbbrevPt(day.dayOfWeek),
                        style = TextStyle(
                            color = if (isToday) GridTodayWeekday else GridTextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 1
                    )
                }
            }
        }

        // Horizontal divider line under weekday names
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(1.dp)
                .background(GridLineColor)
        ) {}

        // 7 vertical columns with vertical divider lines inside each column (stays <= 7 children in outer Row)
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .background(GridSurface)
        ) {
            days.forEachIndexed { index, day ->
                val dayEvents = snapshot.events.filter { it.occursOn(day) }
                val dayTasks = snapshot.tasks.filter { it.dueDateOrNull() == day }
                val items = buildDayGridItems(dayEvents, dayTasks)
                val isToday = day == snapshot.today
                val redDay = isRedDay(day, dayEvents)

                Row(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .fillMaxHeight()
                ) {
                    if (index > 0) {
                        Box(
                            modifier = GlanceModifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(GridLineColor)
                        ) {}
                    }

                    // Max children in Column: 1 (day number) + 5 (items) + 1 (+N) = 7 (safe under Glance's 10-child limit)
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .fillMaxHeight()
                            .padding(horizontal = 2.dp, vertical = 3.dp)
                            .clickable(actionStartActivity(openCalendarIntent))
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .padding(bottom = 3.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (isToday) {
                                Box(
                                    modifier = GlanceModifier
                                        .width(24.dp)
                                        .height(24.dp)
                                        .background(ImageProvider(R.drawable.widget_today_circle)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = day.dayOfMonth.toString(),
                                        style = TextStyle(
                                            color = GridTodayNumberText,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        ),
                                        maxLines = 1
                                    )
                                }
                            } else {
                                Box(
                                    modifier = GlanceModifier
                                        .height(24.dp)
                                        .padding(start = 2.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = day.dayOfMonth.toString(),
                                        style = TextStyle(
                                            color = if (redDay) GridHolidayRed else GridTextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        if (!snapshot.hasCalendarPermission && index == 0 && items.isEmpty()) {
                            Box(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .padding(bottom = 2.dp)
                            ) {
                                Text(
                                    text = "Conectar agenda",
                                    style = TextStyle(
                                        color = GridTodayWeekday,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 2
                                )
                            }
                        }

                        val visibleItems = items.take(MAX_VISIBLE_ITEMS_PER_DAY)
                        visibleItems.forEach { item ->
                            val bgColor = if (item.isTask && item.isCompleted) {
                                CompletedTaskBg
                            } else {
                                val c = opaqueColor(item.colorInt)
                                ColorProvider(day = c, night = c)
                            }
                            val fgColor = if (item.isTask && item.isCompleted) {
                                CompletedTaskText
                            } else if (isDarkColor(item.colorInt)) {
                                WhiteText
                            } else {
                                DarkText
                            }
                            val label = if (item.isTask && item.isCompleted) {
                                "✓ ${item.title}"
                            } else {
                                item.title
                            }

                            Box(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .padding(bottom = 2.dp)
                            ) {
                                Box(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .background(bgColor)
                                        .cornerRadius(4.dp)
                                        .padding(horizontal = 3.dp, vertical = 2.dp)
                                        .clickable(
                                            actionStartActivity(
                                                if (item.isTask) openTasksIntent else openCalendarIntent
                                            )
                                        )
                                ) {
                                    Text(
                                        text = label,
                                        style = TextStyle(
                                            color = fgColor,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            textDecoration = if (item.isTask && item.isCompleted) {
                                                TextDecoration.LineThrough
                                            } else {
                                                TextDecoration.None
                                            }
                                        ),
                                        maxLines = 2
                                    )
                                }
                            }
                        }

                        val remaining = items.size - visibleItems.size
                        if (remaining > 0) {
                            Text(
                                text = "+$remaining",
                                style = TextStyle(
                                    color = GridTextSecondary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
