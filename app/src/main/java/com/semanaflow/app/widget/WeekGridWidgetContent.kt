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
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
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
private val GridTodayWeekday = ColorProvider(day = Color(0xFF60A5FA), night = Color(0xFF60A5FA))
private val GridTodayNumberText = ColorProvider(day = Color(0xFF0F172A), night = Color(0xFFFFFFFF))
private val GridHolidayRed = ColorProvider(day = Color(0xFFDC2626), night = Color(0xFFF87171))
private val CompletedTaskBg = ColorProvider(day = Color(0xFFCBD5E1), night = Color(0xFF334155))
private val CompletedTaskText = ColorProvider(day = Color(0xFF475569), night = Color(0xFF94A3B8))
private val OverflowPillBg = ColorProvider(day = Color(0xFFE2E8F0), night = Color(0xFF2D3748))
private val WhiteText = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFFFFFFFF))
private val DarkText = ColorProvider(day = Color(0xFF0F172A), night = Color(0xFF0F172A))

private val TasksHeaderBg = ColorProvider(day = Color(0xFFF1F5F9), night = Color(0xFF1E2636))
private val TasksTabActiveBg = ColorProvider(day = Color(0xFF4F46E5), night = Color(0xFF818CF8))
private val TasksFilterBg = ColorProvider(day = Color(0xFFE0E7FF), night = Color(0xFF2B2F55))
private val TasksFilterText = ColorProvider(day = Color(0xFF4338CA), night = Color(0xFFA5B4FC))

private const val STANDALONE_GRID_SLOT_ROWS = 5
private const val COMBO_GRID_SLOT_ROWS = 3

internal data class WeekGridItem(
    val title: String,
    val colorInt: Int,
    val isTask: Boolean,
    val isCompleted: Boolean = false
)

internal sealed interface GridCellContent {
    data object Empty : GridCellContent
    data class Item(val item: WeekGridItem) : GridCellContent
    data class Overflow(val count: Int) : GridCellContent
}

internal fun resolveGridCell(
    items: List<WeekGridItem>,
    rowIndex: Int,
    slotRows: Int
): GridCellContent {
    if (slotRows <= 0 || rowIndex < 0 || rowIndex >= slotRows) return GridCellContent.Empty
    return if (items.size <= slotRows) {
        if (rowIndex < items.size) GridCellContent.Item(items[rowIndex]) else GridCellContent.Empty
    } else {
        when {
            rowIndex < slotRows - 1 -> GridCellContent.Item(items[rowIndex])
            else -> GridCellContent.Overflow(items.size - (slotRows - 1))
        }
    }
}

internal fun filterTasksForPanel(
    allTasks: List<TaskEntity>,
    filter: String,
    today: LocalDate,
    weekStart: LocalDate,
    weekEnd: LocalDate
): List<TaskEntity> {
    val filtered = when (filter) {
        WidgetStateKeys.TASK_FILTER_TODAY -> {
            val forDay = allTasks.filter { it.dueDateOrNull() == today }
            val overdue = allTasks.filter { it.isOverdue(today) }
            val undated = allTasks.filter { !it.isCompleted && it.dueDateIso == null }
            (overdue + forDay + undated).distinctBy { it.id }
        }
        WidgetStateKeys.TASK_FILTER_WEEK -> {
            allTasks.filter { task ->
                val d = task.dueDateOrNull()
                d != null && !d.isBefore(weekStart) && !d.isAfter(weekEnd)
            }
        }
        else -> allTasks
    }
    return filtered.sortedWith(
        compareBy<TaskEntity> { it.isCompleted }
            .thenByDescending { it.isOverdue(today) }
            .thenBy { it.dueDateIso ?: "9999-99-99" }
            .thenByDescending { it.priority.sortOrder }
            .thenBy { it.dueTimeIso ?: "99:99" }
    )
}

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
        WeekGridHeaderBar(
            rangeTitle = rangeTitle,
            leftIconRes = R.drawable.ic_widget_settings,
            leftContentDesc = "Alternar modo do widget",
            leftAction = actionRunCallback<ToggleModeAction>(),
            openCalendarIntent = openCalendarIntent
        )

        WeekGridWeekdayRow(days = days, today = snapshot.today)

        WeekGridTable(
            days = days,
            snapshot = snapshot,
            slotRows = STANDALONE_GRID_SLOT_ROWS,
            includeTasksInGrid = true,
            showBottomBorder = false,
            pillMaxLines = 2,
            openCalendarIntent = openCalendarIntent,
            openTasksIntent = openTasksIntent,
            modifier = GlanceModifier.fillMaxWidth().defaultWeight()
        )
    }
}

@Composable
internal fun WeekComboWidgetContent(
    snapshot: WidgetSnapshot,
    openCalendarIntent: Intent,
    openTasksIntent: Intent,
    openNewTaskIntent: Intent,
    locale: Locale
) {
    val days = (0L..6L).map { snapshot.weekStart.plusDays(it) }
    val rangeTitle = formatWeekGridRange(snapshot.weekStart, snapshot.weekEnd, locale)
    val pendingCount = snapshot.panelTasks.count { !it.isCompleted }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GridSurface)
            .cornerRadius(20.dp)
    ) {
        // 1. Slate header bar
        WeekGridHeaderBar(
            rangeTitle = rangeTitle,
            leftIconRes = R.drawable.ic_widget_refresh,
            leftContentDesc = "Atualizar widget",
            leftAction = actionRunCallback<RefreshWidgetAction>(),
            openCalendarIntent = openCalendarIntent
        )

        // 2. Weekday header row
        WeekGridWeekdayRow(days = days, today = snapshot.today)

        // 3. Weekly grid table (events only; tasks appear interactively in the tab below)
        WeekGridTable(
            days = days,
            snapshot = snapshot,
            slotRows = COMBO_GRID_SLOT_ROWS,
            includeTasksInGrid = false,
            showBottomBorder = true,
            pillMaxLines = 1,
            openCalendarIntent = openCalendarIntent,
            openTasksIntent = openTasksIntent,
            modifier = GlanceModifier.fillMaxWidth().defaultWeight()
        )

        // 4. Tasks tab header bar with filter pill and quick add button
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(TasksHeaderBg)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Active tab pill: TAREFAS + pending count
            Row(
                modifier = GlanceModifier
                    .background(TasksTabActiveBg)
                    .cornerRadius(10.dp)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .clickable(actionStartActivity(openTasksIntent)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TAREFAS",
                    style = TextStyle(
                        color = GridHeaderText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.width(5.dp))
                Text(
                    text = pendingCount.toString(),
                    style = TextStyle(
                        color = GridHeaderText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Spacer(modifier = GlanceModifier.width(6.dp))

            // Task filter toggle chip: Todas / Hoje / Semana
            Box(
                modifier = GlanceModifier
                    .background(TasksFilterBg)
                    .cornerRadius(10.dp)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .clickable(actionRunCallback<CycleTaskFilterAction>()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${WidgetStateKeys.taskFilterLabel(snapshot.taskFilter)} ▾",
                    style = TextStyle(
                        color = TasksFilterText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.defaultWeight())

            // Mode switch shortcut (cycles Combo -> Hoje -> Lista -> Grade -> Combo)
            Box(
                modifier = GlanceModifier
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .clickable(actionRunCallback<ToggleModeAction>()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "⇄",
                    style = TextStyle(
                        color = GridTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Spacer(modifier = GlanceModifier.width(4.dp))

            // Quick add task button
            Box(
                modifier = GlanceModifier
                    .width(24.dp)
                    .height(24.dp)
                    .background(TasksTabActiveBg)
                    .cornerRadius(8.dp)
                    .clickable(actionStartActivity(openNewTaskIntent)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+",
                    style = TextStyle(
                        color = GridHeaderText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        // 5. Scrollable interactive tasks list
        LazyColumn(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .background(GridSurface)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            if (snapshot.panelTasks.isEmpty()) {
                item {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                            .clickable(actionStartActivity(openNewTaskIntent)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (snapshot.taskFilter) {
                                WidgetStateKeys.TASK_FILTER_TODAY -> "Nenhuma tarefa para hoje. Toque em + para criar."
                                WidgetStateKeys.TASK_FILTER_WEEK -> "Nenhuma tarefa nesta semana."
                                else -> "Nenhuma tarefa cadastrada. Toque em + para criar."
                            },
                            style = TextStyle(
                                color = GridTextSecondary,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }
            } else {
                items(snapshot.panelTasks.take(15)) { task ->
                    Box(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 3.dp)) {
                        WidgetTaskRow(
                            task = task,
                            openTasksIntent = openTasksIntent,
                            showDueDate = true,
                            today = snapshot.today
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekGridHeaderBar(
    rangeTitle: String,
    leftIconRes: Int,
    leftContentDesc: String,
    leftAction: androidx.glance.action.Action,
    openCalendarIntent: Intent
) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(36.dp)
            .background(ImageProvider(R.drawable.widget_grid_header_bg))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = GlanceModifier
                .size(32.dp)
                .clickable(leftAction),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(leftIconRes),
                contentDescription = leftContentDesc,
                modifier = GlanceModifier.size(19.dp)
            )
        }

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
                    modifier = GlanceModifier.size(17.dp)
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
                    modifier = GlanceModifier.size(17.dp)
                )
            }
        }

        Box(
            modifier = GlanceModifier
                .size(32.dp)
                .clickable(actionStartActivity(openCalendarIntent)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_calendar),
                contentDescription = "Abrir agenda",
                modifier = GlanceModifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun WeekGridWeekdayRow(
    days: List<LocalDate>,
    today: LocalDate
) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(GridSurface)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        days.forEach { day ->
            val isToday = day == today
            Box(
                modifier = GlanceModifier.defaultWeight(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = weekdayAbbrevPt(day.dayOfWeek),
                    style = TextStyle(
                        color = if (isToday) GridTodayWeekday else GridTextPrimary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Row-by-row 7-column calendar table so every horizontal divider aligns cleanly
 * across all 7 columns alongside continuous vertical dividers.
 *
 * Child counts stay strictly <= 10 per container for Jetpack Glance / RemoteViews:
 * - Outer Column: 1 (day numbers) + slotRows (<= 5) + optional 1 (bottom border) <= 7
 * - Each Row: 7 day cells
 * - Each day cell Row: optional 1dp vertical line + 1 content container <= 2
 */
@Composable
private fun WeekGridTable(
    days: List<LocalDate>,
    snapshot: WidgetSnapshot,
    slotRows: Int,
    includeTasksInGrid: Boolean,
    showBottomBorder: Boolean,
    pillMaxLines: Int,
    openCalendarIntent: Intent,
    openTasksIntent: Intent,
    modifier: GlanceModifier = GlanceModifier
) {
    val eventsByDay = days.map { day -> snapshot.events.filter { it.occursOn(day) } }
    val itemsByDay = days.mapIndexed { idx, day ->
        val dayTasks = if (includeTasksInGrid) {
            snapshot.tasks.filter { it.dueDateOrNull() == day }
        } else {
            emptyList()
        }
        buildDayGridItems(eventsByDay[idx], dayTasks)
    }

    Column(modifier = modifier.background(GridSurface)) {
        // Day numbers row with top horizontal divider
        Column(modifier = GlanceModifier.fillMaxWidth()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(GridLineColor)
            ) {}

            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(25.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                days.forEachIndexed { index, day ->
                    val isToday = day == snapshot.today
                    val redDay = isRedDay(day, eventsByDay[index])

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
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .fillMaxHeight()
                                .clickable(actionStartActivity(openCalendarIntent)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isToday) {
                                Box(
                                    modifier = GlanceModifier
                                        .width(21.dp)
                                        .height(21.dp)
                                        .background(ImageProvider(R.drawable.widget_today_circle)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = day.dayOfMonth.toString(),
                                        style = TextStyle(
                                            color = GridTodayNumberText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        ),
                                        maxLines = 1
                                    )
                                }
                            } else {
                                Text(
                                    text = day.dayOfMonth.toString(),
                                    style = TextStyle(
                                        color = if (redDay) GridHolidayRed else GridTextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Uniform event/task rows separated by full-width horizontal lines
        for (rowIndex in 0 until slotRows) {
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
            ) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(GridLineColor)
                ) {}

                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                ) {
                    days.forEachIndexed { colIndex, _ ->
                        val cell = resolveGridCell(itemsByDay[colIndex], rowIndex, slotRows)
                        Row(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .fillMaxHeight()
                        ) {
                            if (colIndex > 0) {
                                Box(
                                    modifier = GlanceModifier
                                        .width(1.dp)
                                        .fillMaxHeight()
                                        .background(GridLineColor)
                                ) {}
                            }
                            Box(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .fillMaxHeight()
                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                                    .clickable(actionStartActivity(openCalendarIntent)),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                when (cell) {
                                    is GridCellContent.Item -> {
                                        val item = cell.item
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
                                                    fontSize = if (pillMaxLines == 1) 8.5.sp else 9.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    textDecoration = if (item.isTask && item.isCompleted) {
                                                        TextDecoration.LineThrough
                                                    } else {
                                                        TextDecoration.None
                                                    }
                                                ),
                                                maxLines = pillMaxLines
                                            )
                                        }
                                    }
                                    is GridCellContent.Overflow -> {
                                        Box(
                                            modifier = GlanceModifier
                                                .fillMaxWidth()
                                                .background(OverflowPillBg)
                                                .cornerRadius(4.dp)
                                                .padding(horizontal = 3.dp, vertical = 1.dp)
                                                .clickable(actionStartActivity(openCalendarIntent)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "+${cell.count}",
                                                style = TextStyle(
                                                    color = GridTextSecondary,
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    textAlign = TextAlign.Center
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    GridCellContent.Empty -> {
                                        if (!snapshot.hasCalendarPermission && rowIndex == 0 && colIndex == 0 && snapshot.events.isEmpty()) {
                                            Text(
                                                text = "Agenda",
                                                style = TextStyle(
                                                    color = GridTodayWeekday,
                                                    fontSize = 8.sp,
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
            }
        }

        if (showBottomBorder) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(GridLineColor)
            ) {}
        }
    }
}
