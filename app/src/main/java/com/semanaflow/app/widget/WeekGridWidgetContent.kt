package com.semanaflow.app.widget

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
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
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val GridHeaderText = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFFFFFFFF))
private val WhiteText = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFFFFFFFF))
private val DarkText = ColorProvider(day = Color(0xFF0F172A), night = Color(0xFF0F172A))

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
    locale: Locale = Locale("pt", "BR"),
    compact: Boolean = false
): String {
    return if (weekStart.month == weekEnd.month) {
        if (compact) {
            val shortM = weekEnd.format(DateTimeFormatter.ofPattern("MMM", locale)).trimEnd('.').lowercase(locale)
            "${weekStart.dayOfMonth}–${weekEnd.dayOfMonth} $shortM"
        } else {
            val monthName = weekEnd.format(DateTimeFormatter.ofPattern("MMMM", locale)).lowercase(locale)
            "${weekStart.dayOfMonth} – ${weekEnd.dayOfMonth} de $monthName"
        }
    } else {
        val shortMonth = DateTimeFormatter.ofPattern("MMM", locale)
        val startM = weekStart.format(shortMonth).trimEnd('.').lowercase(locale)
        val endM = weekEnd.format(shortMonth).trimEnd('.').lowercase(locale)
        "${weekStart.dayOfMonth} $startM – ${weekEnd.dayOfMonth} $endM"
    }
}

internal fun formatMonthTitle(
    yearMonth: YearMonth,
    locale: Locale = Locale("pt", "BR"),
    compact: Boolean = false
): String {
    val pattern = if (compact) "MMM yyyy" else "MMMM yyyy"
    return yearMonth.atDay(1)
        .format(DateTimeFormatter.ofPattern(pattern, locale))
        .replace(".", "")
        .replaceFirstChar { it.titlecase(locale) }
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
    openConfigIntent: Intent,
    openCalendarIntent: Intent,
    openTasksIntent: Intent,
    locale: Locale
) {
    val settings = snapshot.settings
    val palette = resolvePalette(settings)
    val days = computeVisibleWeekDays(snapshot.weekStart, settings.showWeekends)
    val isCompactWidth = LocalSize.current.width < 320.dp
    val rangeTitle = formatWeekGridRange(days.first(), days.last(), locale, compact = isCompactWidth)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(palette.surfaceBg)
            .cornerRadius(20.dp)
    ) {
        WidgetCalendarHeaderBar(
            title = rangeTitle,
            widgetKindKey = snapshot.widgetKindKey,
            isTasksViewActive = false,
            showNavArrows = true,
            palette = palette,
            openConfigIntent = openConfigIntent
        )

        WeekGridWeekdayRow(
            days = days,
            today = snapshot.today,
            palette = palette,
            fontScale = settings.fontScale
        )

        WeekGridTable(
            days = days,
            snapshot = snapshot,
            settings = settings,
            palette = palette,
            slotRows = settings.gridRows,
            includeTasksInGrid = settings.showTasksInGrid,
            showBottomBorder = false,
            pillMaxLines = 2,
            openCalendarIntent = openCalendarIntent,
            openTasksIntent = openTasksIntent,
            modifier = GlanceModifier.fillMaxWidth().defaultWeight()
        )
    }
}

@Composable
internal fun MonthGridWidgetContent(
    snapshot: WidgetSnapshot,
    openConfigIntent: Intent,
    openCalendarIntent: Intent,
    openTasksIntent: Intent,
    locale: Locale
) {
    val settings = snapshot.settings
    val palette = resolvePalette(settings)
    val monthWeeks = computeMonthWeeks(snapshot.targetMonth, settings.startOnSunday, settings.showWeekends)
    val headerDays = monthWeeks.first()
    val isCompactWidth = LocalSize.current.width < 300.dp
    val monthTitle = formatMonthTitle(snapshot.targetMonth, locale, compact = isCompactWidth)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(palette.surfaceBg)
            .cornerRadius(20.dp)
    ) {
        WidgetCalendarHeaderBar(
            title = monthTitle,
            widgetKindKey = snapshot.widgetKindKey,
            isTasksViewActive = false,
            showNavArrows = true,
            palette = palette,
            openConfigIntent = openConfigIntent
        )

        WeekGridWeekdayRow(
            days = headerDays,
            today = snapshot.today,
            palette = palette,
            fontScale = settings.fontScale
        )

        // Month grid body: up to 6 week rows (safe under Glance's 10-child limit)
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .background(palette.surfaceBg)
        ) {
            monthWeeks.forEach { weekDays ->
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                ) {
                    if (settings.showHorizontalLines) {
                        Box(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(palette.lineColor)
                        ) {}
                    }

                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight()
                    ) {
                        weekDays.forEachIndexed { colIndex, day ->
                            val isToday = day == snapshot.today
                            val inCurrentMonth = day.month == snapshot.targetMonth.month
                            val dayEvents = snapshot.events.filter { it.occursOn(day) }
                            val dayTasks = if (settings.showTasksInGrid) {
                                snapshot.tasks.filter { it.dueDateOrNull() == day }
                            } else {
                                emptyList()
                            }
                            val items = buildDayGridItems(dayEvents, dayTasks)
                            val redDay = isRedDay(day, dayEvents)
                            val maxItems = settings.monthEventRows.coerceIn(1, 3)

                            Row(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .fillMaxHeight()
                            ) {
                                if (colIndex > 0 && settings.showVerticalLines) {
                                    Box(
                                        modifier = GlanceModifier
                                            .width(1.dp)
                                            .fillMaxHeight()
                                            .background(palette.lineColor)
                                    ) {}
                                }

                                // Max children in Column: 1 (day number) + maxItems (<= 3) + 1 (+N) = 5 <= 10
                                Column(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .fillMaxHeight()
                                        .padding(horizontal = 1.dp, vertical = 1.dp)
                                        .clickable(actionStartActivity(openCalendarIntent))
                                ) {
                                    Box(
                                        modifier = GlanceModifier.fillMaxWidth().padding(bottom = 1.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isToday) {
                                            Box(
                                                modifier = GlanceModifier
                                                    .width(17.dp)
                                                    .height(17.dp)
                                                    .background(ImageProvider(R.drawable.widget_today_circle)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = day.dayOfMonth.toString(),
                                                    style = TextStyle(
                                                        color = palette.todayNumberText,
                                                        fontSize = 9.5.sp,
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
                                                    color = when {
                                                        !inCurrentMonth -> palette.textMuted
                                                        redDay -> palette.holidayRed
                                                        else -> palette.textPrimary
                                                    },
                                                    fontSize = 9.5.sp,
                                                    fontWeight = if (inCurrentMonth) FontWeight.Bold else FontWeight.Normal,
                                                    textAlign = TextAlign.Center
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    val visible = items.take(if (items.size > maxItems) maxItems - 1 else maxItems)
                                    visible.forEach { item ->
                                        val bgColor = if (item.isTask && item.isCompleted) {
                                            palette.completedTaskBg
                                        } else {
                                            val c = opaqueColor(item.colorInt)
                                            ColorProvider(day = c, night = c)
                                        }
                                        val fgColor = if (item.isTask && item.isCompleted) {
                                            palette.completedTaskText
                                        } else if (isDarkColor(item.colorInt)) {
                                            WhiteText
                                        } else {
                                            DarkText
                                        }
                                        Box(
                                            modifier = GlanceModifier
                                                .fillMaxWidth()
                                                .padding(bottom = 1.dp)
                                        ) {
                                            Box(
                                                modifier = GlanceModifier
                                                    .fillMaxWidth()
                                                    .background(bgColor)
                                                    .cornerRadius(2.dp)
                                                    .padding(horizontal = 2.dp, vertical = 1.dp)
                                                    .clickable(
                                                        actionStartActivity(
                                                            if (item.isTask) openTasksIntent else openCalendarIntent
                                                        )
                                                    )
                                            ) {
                                                Text(
                                                    text = item.title,
                                                    style = TextStyle(
                                                        color = fgColor,
                                                        fontSize = settings.fontScale.monthPillSp.sp,
                                                        fontWeight = FontWeight.Medium
                                                    ),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    val remaining = items.size - visible.size
                                    if (remaining > 0) {
                                        Text(
                                            text = "+$remaining",
                                            style = TextStyle(
                                                color = palette.textSecondary,
                                                fontSize = 7.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center
                                            ),
                                            maxLines = 1,
                                            modifier = GlanceModifier.fillMaxWidth()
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
}

@Composable
internal fun TasksOnlyWidgetContent(
    snapshot: WidgetSnapshot,
    openConfigIntent: Intent,
    openTasksIntent: Intent,
    openNewTaskIntent: Intent
) {
    val settings = snapshot.settings
    val palette = resolvePalette(settings)
    val pendingCount = snapshot.panelTasks.count { !it.isCompleted }
    val kindParams = actionParametersOf(WidgetActionParams.WIDGET_KIND to snapshot.widgetKindKey)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(palette.surfaceBg)
            .cornerRadius(20.dp)
    ) {
        // Same header bar: gear opens settings, tasks button is highlighted and returns to Weekly/Monthly view
        WidgetCalendarHeaderBar(
            title = "Tarefas ($pendingCount)",
            widgetKindKey = snapshot.widgetKindKey,
            isTasksViewActive = true,
            showNavArrows = false,
            palette = palette,
            openConfigIntent = openConfigIntent
        )

        // Filter strip + quick add + refresh
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(palette.tasksHeaderBg)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .background(palette.filterBg)
                    .cornerRadius(10.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .clickable(actionRunCallback<CycleTaskFilterAction>(kindParams)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Filtro: ${WidgetStateKeys.taskFilterLabel(snapshot.taskFilter)} ▾",
                    style = TextStyle(
                        color = palette.filterText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.defaultWeight())

            Box(
                modifier = GlanceModifier
                    .background(palette.overflowBg)
                    .cornerRadius(8.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .clickable(actionRunCallback<RefreshWidgetAction>(kindParams)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "↻",
                    style = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Spacer(modifier = GlanceModifier.width(6.dp))

            Box(
                modifier = GlanceModifier
                    .background(palette.accentBg)
                    .cornerRadius(8.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .clickable(actionStartActivity(openNewTaskIntent)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+ Nova",
                    style = TextStyle(
                        color = GridHeaderText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        if (settings.showHorizontalLines) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.lineColor)
            ) {}
        }

        TasksPanelList(
            snapshot = snapshot,
            palette = palette,
            openTasksIntent = openTasksIntent,
            openNewTaskIntent = openNewTaskIntent,
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .background(palette.surfaceBg)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@Composable
internal fun WeekComboWidgetContent(
    snapshot: WidgetSnapshot,
    openConfigIntent: Intent,
    openCalendarIntent: Intent,
    openTasksIntent: Intent,
    openNewTaskIntent: Intent,
    locale: Locale
) {
    val settings = snapshot.settings
    val palette = resolvePalette(settings)
    val days = computeVisibleWeekDays(snapshot.weekStart, settings.showWeekends)
    val isCompactWidth = LocalSize.current.width < 320.dp
    val rangeTitle = formatWeekGridRange(days.first(), days.last(), locale, compact = isCompactWidth)
    val pendingCount = snapshot.panelTasks.count { !it.isCompleted }
    val kindParams = actionParametersOf(WidgetActionParams.WIDGET_KIND to snapshot.widgetKindKey)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(palette.surfaceBg)
            .cornerRadius(20.dp)
    ) {
        // 1. Header bar with gear (settings), large < >, and tasks toggle button
        WidgetCalendarHeaderBar(
            title = rangeTitle,
            widgetKindKey = snapshot.widgetKindKey,
            isTasksViewActive = false,
            showNavArrows = true,
            palette = palette,
            openConfigIntent = openConfigIntent
        )

        // 2. Weekday header row
        WeekGridWeekdayRow(
            days = days,
            today = snapshot.today,
            palette = palette,
            fontScale = settings.fontScale
        )

        // 3. Weekly grid table
        WeekGridTable(
            days = days,
            snapshot = snapshot,
            settings = settings,
            palette = palette,
            slotRows = settings.gridRows.coerceIn(2, 4),
            includeTasksInGrid = settings.showTasksInGrid,
            showBottomBorder = settings.showHorizontalLines,
            pillMaxLines = 1,
            openCalendarIntent = openCalendarIntent,
            openTasksIntent = openTasksIntent,
            modifier = GlanceModifier.fillMaxWidth().defaultWeight()
        )

        // 4. Tasks tab header bar with filter pill and quick add button
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(palette.tasksHeaderBg)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier
                    .background(palette.accentBg)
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

            Box(
                modifier = GlanceModifier
                    .background(palette.filterBg)
                    .cornerRadius(10.dp)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .clickable(actionRunCallback<CycleTaskFilterAction>(kindParams)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${WidgetStateKeys.taskFilterLabel(snapshot.taskFilter)} ▾",
                    style = TextStyle(
                        color = palette.filterText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.defaultWeight())

            Box(
                modifier = GlanceModifier
                    .width(26.dp)
                    .height(24.dp)
                    .background(palette.overflowBg)
                    .cornerRadius(7.dp)
                    .clickable(actionRunCallback<RefreshWidgetAction>(kindParams)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "↻",
                    style = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Spacer(modifier = GlanceModifier.width(5.dp))

            Box(
                modifier = GlanceModifier
                    .width(24.dp)
                    .height(24.dp)
                    .background(palette.accentBg)
                    .cornerRadius(7.dp)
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
        TasksPanelList(
            snapshot = snapshot,
            palette = palette,
            openTasksIntent = openTasksIntent,
            openNewTaskIntent = openNewTaskIntent,
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .background(palette.surfaceBg)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun TasksPanelList(
    snapshot: WidgetSnapshot,
    palette: ResolvedWidgetPalette,
    openTasksIntent: Intent,
    openNewTaskIntent: Intent,
    modifier: GlanceModifier
) {
    LazyColumn(modifier = modifier) {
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
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                    )
                }
            }
        } else {
            items(snapshot.panelTasks.take(20)) { task ->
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

@Composable
private fun WidgetCalendarHeaderBar(
    title: String,
    widgetKindKey: String,
    isTasksViewActive: Boolean,
    showNavArrows: Boolean,
    palette: ResolvedWidgetPalette,
    openConfigIntent: Intent
) {
    val kindParams = actionParametersOf(WidgetActionParams.WIDGET_KIND to widgetKindKey)

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(44.dp)
            .background(palette.headerBg)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Gear icon opens full WidgetConfigActivity
        Box(
            modifier = GlanceModifier
                .width(34.dp)
                .height(38.dp)
                .clickable(actionStartActivity(openConfigIntent)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_settings),
                contentDescription = "Configurações do widget",
                modifier = GlanceModifier.size(21.dp)
            )
        }

        // Center: Large navigation arrows + period title (or Tasks title)
        Row(
            modifier = GlanceModifier.defaultWeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showNavArrows) {
                Box(
                    modifier = GlanceModifier
                        .width(38.dp)
                        .height(36.dp)
                        .background(ImageProvider(R.drawable.widget_nav_btn_bg))
                        .clickable(actionRunCallback<PrevPeriodAction>(kindParams)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_chevron_left),
                        contentDescription = "Período anterior",
                        modifier = GlanceModifier.size(23.dp)
                    )
                }

                Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .height(36.dp)
                        .padding(horizontal = 4.dp)
                        .clickable(actionRunCallback<ResetPeriodAction>(kindParams)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        style = TextStyle(
                            color = GridHeaderText,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 1
                    )
                }

                Box(
                    modifier = GlanceModifier
                        .width(38.dp)
                        .height(36.dp)
                        .background(ImageProvider(R.drawable.widget_nav_btn_bg))
                        .clickable(actionRunCallback<NextPeriodAction>(kindParams)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_chevron_right),
                        contentDescription = "Próximo período",
                        modifier = GlanceModifier.size(23.dp)
                    )
                }
            } else {
                Text(
                    text = title,
                    style = TextStyle(
                        color = GridHeaderText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = GlanceModifier.width(4.dp))

        // Right: Dedicated toggle button between Calendar view and Tasks view
        Box(
            modifier = GlanceModifier
                .width(36.dp)
                .height(36.dp)
                .background(
                    ImageProvider(
                        if (isTasksViewActive) R.drawable.widget_nav_active_bg
                        else R.drawable.widget_nav_btn_bg
                    )
                )
                .clickable(actionRunCallback<ToggleTasksViewAction>(kindParams)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(
                    if (isTasksViewActive) R.drawable.ic_widget_calendar
                    else R.drawable.ic_widget_tasks
                ),
                contentDescription = if (isTasksViewActive) "Voltar para visão do calendário" else "Alternar para tarefas",
                modifier = GlanceModifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun WeekGridWeekdayRow(
    days: List<LocalDate>,
    today: LocalDate,
    palette: ResolvedWidgetPalette,
    fontScale: WidgetFontScale
) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(palette.surfaceBg)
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
                        color = if (isToday) palette.todayWeekday else palette.textPrimary,
                        fontSize = fontScale.weekdaySp.sp,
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
 * Row-by-row calendar table (5 or 7 columns) so every horizontal divider aligns cleanly
 * across all visible columns alongside continuous vertical dividers.
 */
@Composable
private fun WeekGridTable(
    days: List<LocalDate>,
    snapshot: WidgetSnapshot,
    settings: WidgetSettings,
    palette: ResolvedWidgetPalette,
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

    Column(modifier = modifier.background(palette.surfaceBg)) {
        // Day numbers row
        Column(modifier = GlanceModifier.fillMaxWidth()) {
            if (settings.showHorizontalLines) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(palette.lineColor)
                ) {}
            }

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
                        if (index > 0 && settings.showVerticalLines) {
                            Box(
                                modifier = GlanceModifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(palette.lineColor)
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
                                            color = palette.todayNumberText,
                                            fontSize = settings.fontScale.dayNumberSp.sp,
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
                                        color = if (redDay) palette.holidayRed else palette.textPrimary,
                                        fontSize = settings.fontScale.dayNumberSp.sp,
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
        val safeRows = slotRows.coerceIn(2, 6)
        for (rowIndex in 0 until safeRows) {
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
            ) {
                if (settings.showHorizontalLines) {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(palette.lineColor)
                    ) {}
                }

                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                ) {
                    days.forEachIndexed { colIndex, _ ->
                        val cell = resolveGridCell(itemsByDay[colIndex], rowIndex, safeRows)
                        Row(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .fillMaxHeight()
                        ) {
                            if (colIndex > 0 && settings.showVerticalLines) {
                                Box(
                                    modifier = GlanceModifier
                                        .width(1.dp)
                                        .fillMaxHeight()
                                        .background(palette.lineColor)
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
                                            palette.completedTaskBg
                                        } else {
                                            val c = opaqueColor(item.colorInt)
                                            ColorProvider(day = c, night = c)
                                        }
                                        val fgColor = if (item.isTask && item.isCompleted) {
                                            palette.completedTaskText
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
                                                    fontSize = if (pillMaxLines == 1) {
                                                        (settings.fontScale.pillSp - 0.5f).sp
                                                    } else {
                                                        settings.fontScale.pillSp.sp
                                                    },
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
                                                .background(palette.overflowBg)
                                                .cornerRadius(4.dp)
                                                .padding(horizontal = 3.dp, vertical = 1.dp)
                                                .clickable(actionStartActivity(openCalendarIntent)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "+${cell.count}",
                                                style = TextStyle(
                                                    color = palette.textSecondary,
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
                                                    color = palette.todayWeekday,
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
                    .background(palette.lineColor)
            ) {}
        }
    }
}
