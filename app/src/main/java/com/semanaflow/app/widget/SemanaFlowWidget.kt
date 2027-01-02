package com.semanaflow.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import com.semanaflow.app.MainActivity
import com.semanaflow.app.SemanaFlowApp
import com.semanaflow.app.data.model.CalendarEvent
import com.semanaflow.app.data.model.TaskEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val BgSurface = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF161C27))
private val CardSurface = ColorProvider(day = Color(0xFFF3F5FA), night = Color(0xFF202837))
private val PillSurface = ColorProvider(day = Color(0xFFEEF2FF), night = Color(0xFF2B2F55))
private val AccentIndigo = ColorProvider(day = Color(0xFF4F46E5), night = Color(0xFF818CF8))
private val AccentTeal = ColorProvider(day = Color(0xFF0D9488), night = Color(0xFF2DD4BF))
private val TextPrimary = ColorProvider(day = Color(0xFF0F172A), night = Color(0xFFF1F5F9))
private val TextSecondary = ColorProvider(day = Color(0xFF64748B), night = Color(0xFF94A3B8))
private val TextOnAccent = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFFFFFFFF))
private val CheckBorder = ColorProvider(day = Color(0xFF94A3B8), night = Color(0xFF64748B))
private val DividerColor = ColorProvider(day = Color(0xFFE2E8F0), night = Color(0xFF2D3748))

open class SemanaFlowWidget(
    private val defaultMode: String = WidgetStateKeys.MODE_TODAY,
    private val widgetKindKey: String = WidgetKind.MAIN.key
) : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<Preferences> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val settings = WidgetStateKeys.readSettings(prefs, defaultMode)
        val mode = settings.mode
        val offset = prefs[WidgetStateKeys.OFFSET] ?: 0
        val taskFilter = prefs[WidgetStateKeys.TASK_FILTER] ?: WidgetStateKeys.TASK_FILTER_ALL
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)

        val app = context.applicationContext as SemanaFlowApp
        val today = LocalDate.now()
        val data = withContext(Dispatchers.IO) {
            val selectedIds = app.preferences.selectedCalendarIds.first()
            val hasCalPerm = app.calendarRepository.hasReadPermission()
            val targetDate = today.plusDays(offset.toLong())
            val weekStart = computeWeekStart(
                referenceDate = today,
                weekOffset = offset,
                startOnSunday = settings.startOnSunday,
                showWeekends = settings.showWeekends
            )
            val weekEnd = weekStart.plusDays(6)
            val targetMonth = YearMonth.from(today.withDayOfMonth(1).plusMonths(offset.toLong()))

            val (queryStart, queryEnd) = when {
                WidgetStateKeys.isMonthMode(mode) -> {
                    val monthWeeks = computeMonthWeeks(targetMonth, settings.startOnSunday, settings.showWeekends)
                    monthWeeks.first().first() to monthWeeks.last().last()
                }
                WidgetStateKeys.isWeekMode(mode) -> weekStart to weekEnd
                else -> targetDate to targetDate
            }

            val events = if (hasCalPerm && mode != WidgetStateKeys.MODE_TASKS_ONLY) {
                app.calendarRepository.getEvents(queryStart, queryEnd, selectedIds)
            } else {
                emptyList()
            }

            val allTasks = app.taskRepository.getAll()
            val relevantTasks = when {
                WidgetStateKeys.isMonthMode(mode) || WidgetStateKeys.isWeekMode(mode) -> {
                    allTasks.filter { task ->
                        val d = task.dueDateOrNull()
                        d != null && !d.isBefore(queryStart) && !d.isAfter(queryEnd)
                    }
                }
                else -> {
                    val forDay = allTasks.filter { it.dueDateOrNull() == targetDate }
                    val overdue = if (offset == 0) allTasks.filter { it.isOverdue(today) } else emptyList()
                    val undated = if (offset == 0) allTasks.filter { !it.isCompleted && it.dueDateIso == null } else emptyList()
                    (overdue + forDay + undated).distinctBy { it.id }
                }
            }

            val panelTasks = filterTasksForPanel(
                allTasks = allTasks,
                filter = taskFilter,
                today = today,
                weekStart = weekStart,
                weekEnd = weekEnd
            )

            WidgetSnapshot(
                appWidgetId = appWidgetId,
                widgetKindKey = widgetKindKey,
                settings = settings,
                mode = mode,
                offset = offset,
                taskFilter = taskFilter,
                today = today,
                targetDate = targetDate,
                targetMonth = targetMonth,
                weekStart = weekStart,
                weekEnd = weekEnd,
                hasCalendarPermission = hasCalPerm,
                events = events,
                tasks = relevantTasks.sortedWith(
                    compareBy<TaskEntity> { it.isCompleted }
                        .thenByDescending { it.priority.sortOrder }
                        .thenBy { it.dueTimeIso ?: "99:99" }
                ),
                panelTasks = panelTasks
            )
        }

        provideContent {
            WidgetContent(context = context, snapshot = data)
        }
    }
}

internal data class WidgetSnapshot(
    val appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
    val widgetKindKey: String = WidgetKind.MAIN.key,
    val settings: WidgetSettings = WidgetSettings(),
    val mode: String,
    val offset: Int,
    val taskFilter: String = WidgetStateKeys.TASK_FILTER_ALL,
    val today: LocalDate,
    val targetDate: LocalDate,
    val targetMonth: YearMonth = YearMonth.from(today),
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val hasCalendarPermission: Boolean,
    val events: List<CalendarEvent>,
    val tasks: List<TaskEntity>,
    val panelTasks: List<TaskEntity> = emptyList()
)

@Composable
private fun WidgetContent(context: Context, snapshot: WidgetSnapshot) {
    val ptBr = Locale("pt", "BR")
    val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM", ptBr)
    val shortDayFmt = DateTimeFormatter.ofPattern("d MMM", ptBr)

    val openConfigIntent = Intent(context, WidgetConfigActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        data = Uri.parse("semanaflow://widget-config/${snapshot.appWidgetId}/${snapshot.widgetKindKey}")
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, snapshot.appWidgetId)
        putExtra(WidgetConfigActivity.EXTRA_WIDGET_KIND, snapshot.widgetKindKey)
    }
    val openCalendarIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_START_TAB, MainActivity.TAB_CALENDAR)
    }
    val openTasksIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_START_TAB, MainActivity.TAB_TASKS)
    }
    val openNewTaskIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_START_TAB, MainActivity.TAB_TASKS)
        putExtra(MainActivity.EXTRA_OPEN_NEW_TASK, true)
    }

    when (snapshot.mode) {
        WidgetStateKeys.MODE_WEEK_GRID -> {
            WeekGridWidgetContent(
                snapshot = snapshot,
                openConfigIntent = openConfigIntent,
                openCalendarIntent = openCalendarIntent,
                openTasksIntent = openTasksIntent,
                locale = ptBr
            )
            return
        }
        WidgetStateKeys.MODE_MONTH_GRID -> {
            MonthGridWidgetContent(
                snapshot = snapshot,
                openConfigIntent = openConfigIntent,
                openCalendarIntent = openCalendarIntent,
                openTasksIntent = openTasksIntent,
                locale = ptBr
            )
            return
        }
        WidgetStateKeys.MODE_WEEK_COMBO -> {
            WeekComboWidgetContent(
                snapshot = snapshot,
                openConfigIntent = openConfigIntent,
                openCalendarIntent = openCalendarIntent,
                openTasksIntent = openTasksIntent,
                openNewTaskIntent = openNewTaskIntent,
                locale = ptBr
            )
            return
        }
        WidgetStateKeys.MODE_TASKS_ONLY -> {
            TasksOnlyWidgetContent(
                snapshot = snapshot,
                openConfigIntent = openConfigIntent,
                openTasksIntent = openTasksIntent,
                openNewTaskIntent = openNewTaskIntent
            )
            return
        }
    }

    val titleText = if (snapshot.mode == WidgetStateKeys.MODE_WEEK) {
        "${snapshot.weekStart.format(shortDayFmt)} – ${snapshot.weekEnd.format(shortDayFmt)}"
    } else {
        when (snapshot.targetDate) {
            snapshot.today -> "Hoje · ${snapshot.targetDate.format(shortDayFmt)}"
            snapshot.today.plusDays(1) -> "Amanhã · ${snapshot.targetDate.format(shortDayFmt)}"
            snapshot.today.minusDays(1) -> "Ontem · ${snapshot.targetDate.format(shortDayFmt)}"
            else -> snapshot.targetDate.format(dayFmt).replaceFirstChar { it.uppercase() }
        }
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(BgSurface)
            .cornerRadius(22.dp)
            .padding(12.dp)
    ) {
        // Header row: date label + mode switch + quick add task button
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity(openCalendarIntent))
            ) {
                Text(
                    text = "SemanaFlow",
                    style = TextStyle(
                        color = AccentIndigo,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = titleText,
                    style = TextStyle(
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }

            val kindParams = actionParametersOf(WidgetActionParams.WIDGET_KIND to snapshot.widgetKindKey)

            // Mode toggle pill
            Box(
                modifier = GlanceModifier
                    .background(PillSurface)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 9.dp, vertical = 5.dp)
                    .clickable(actionRunCallback<ToggleModeAction>(kindParams)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when (snapshot.mode) {
                        WidgetStateKeys.MODE_WEEK -> "Lista ⇄"
                        WidgetStateKeys.MODE_WEEK_GRID -> "Grade ⇄"
                        WidgetStateKeys.MODE_MONTH_GRID -> "Mês ⇄"
                        WidgetStateKeys.MODE_WEEK_COMBO -> "Combo ⇄"
                        WidgetStateKeys.MODE_TASKS_ONLY -> "Tarefas ⇄"
                        else -> "Hoje ⇄"
                    },
                    style = TextStyle(
                        color = AccentIndigo,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Spacer(modifier = GlanceModifier.width(5.dp))

            // Widget settings button
            Box(
                modifier = GlanceModifier
                    .width(30.dp)
                    .height(30.dp)
                    .background(CardSurface)
                    .cornerRadius(10.dp)
                    .clickable(actionStartActivity(openConfigIntent)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "⚙",
                    style = TextStyle(
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Spacer(modifier = GlanceModifier.width(5.dp))

            // Quick add task button
            Box(
                modifier = GlanceModifier
                    .width(30.dp)
                    .height(30.dp)
                    .background(AccentIndigo)
                    .cornerRadius(10.dp)
                    .clickable(actionStartActivity(openNewTaskIntent)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+",
                    style = TextStyle(
                        color = TextOnAccent,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        val navParams = actionParametersOf(WidgetActionParams.WIDGET_KIND to snapshot.widgetKindKey)

        // Navigation strip: <  Hoje  >  ↻
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavPill(
                label = "‹",
                onClick = actionRunCallback<PrevPeriodAction>(navParams)
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Box(
                modifier = GlanceModifier
                    .height(32.dp)
                    .background(if (snapshot.offset == 0) PillSurface else CardSurface)
                    .cornerRadius(10.dp)
                    .padding(horizontal = 10.dp)
                    .clickable(actionRunCallback<ResetPeriodAction>(navParams)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (snapshot.mode == WidgetStateKeys.MODE_WEEK) "Esta semana" else "Hoje",
                    style = TextStyle(
                        color = if (snapshot.offset == 0) AccentIndigo else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
            Spacer(modifier = GlanceModifier.width(6.dp))
            NavPill(
                label = "›",
                onClick = actionRunCallback<NextPeriodAction>(navParams)
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = "${snapshot.events.size} ev · ${snapshot.tasks.count { !it.isCompleted }} tar",
                style = TextStyle(color = TextSecondary, fontSize = 10.sp)
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Box(
                modifier = GlanceModifier
                    .width(30.dp)
                    .height(30.dp)
                    .background(CardSurface)
                    .cornerRadius(8.dp)
                    .clickable(actionRunCallback<RefreshWidgetAction>(navParams)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "↻",
                    style = TextStyle(color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(8.dp))
        Box(modifier = GlanceModifier.fillMaxWidth().height(1.dp).background(DividerColor)) {}
        Spacer(modifier = GlanceModifier.height(6.dp))

        if (snapshot.mode == WidgetStateKeys.MODE_WEEK) {
            WeekModeBody(snapshot, openCalendarIntent, openTasksIntent, ptBr)
        } else {
            TodayModeBody(snapshot, openCalendarIntent, openTasksIntent)
        }
    }
}

@Composable
private fun NavPill(
    label: String,
    onClick: androidx.glance.action.Action
) {
    Box(
        modifier = GlanceModifier
            .width(36.dp)
            .height(32.dp)
            .background(CardSurface)
            .cornerRadius(9.dp)
            .clickable(onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = TextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
private fun TodayModeBody(
    snapshot: WidgetSnapshot,
    openCalendarIntent: Intent,
    openTasksIntent: Intent
) {
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
        if (!snapshot.hasCalendarPermission) {
            item {
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(PillSurface)
                        .cornerRadius(10.dp)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .clickable(actionStartActivity(openCalendarIntent)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Toque para conectar seu Google Agenda",
                        style = TextStyle(color = AccentIndigo, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    )
                }
                Spacer(modifier = GlanceModifier.height(6.dp))
            }
        } else if (snapshot.events.isNotEmpty()) {
            item {
                Text(
                    text = "COMPROMISSOS",
                    style = TextStyle(
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.height(3.dp))
            }
            items(snapshot.events.take(4)) { event ->
                val timeLabel = if (event.allDay) {
                    "Dia todo"
                } else {
                    event.startZoned().format(timeFmt)
                }
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(CardSurface)
                        .cornerRadius(10.dp)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .clickable(actionStartActivity(openCalendarIntent)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = GlanceModifier
                            .width(4.dp)
                            .height(18.dp)
                            .background(Color(event.colorInt))
                            .cornerRadius(2.dp)
                    ) {}
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    Text(
                        text = timeLabel,
                        style = TextStyle(
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    Text(
                        text = event.title,
                        style = TextStyle(
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
                Spacer(modifier = GlanceModifier.height(4.dp))
            }
            item { Spacer(modifier = GlanceModifier.height(4.dp)) }
        }

        item {
            Row(
                modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity(openTasksIntent)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TAREFAS",
                    style = TextStyle(
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier.defaultWeight()
                )
                Text(
                    text = "Ver todas ›",
                    style = TextStyle(color = AccentIndigo, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                )
            }
            Spacer(modifier = GlanceModifier.height(3.dp))
        }

        if (snapshot.tasks.isEmpty()) {
            item {
                Text(
                    text = if (snapshot.events.isEmpty()) {
                        "Dia livre! Toque em + para adicionar uma tarefa."
                    } else {
                        "Nenhuma tarefa para este dia."
                    },
                    style = TextStyle(color = TextSecondary, fontSize = 12.sp),
                    modifier = GlanceModifier.padding(vertical = 8.dp)
                )
            }
        } else {
            items(snapshot.tasks.take(6)) { task ->
                WidgetTaskRow(task = task, openTasksIntent = openTasksIntent)
                Spacer(modifier = GlanceModifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun WeekModeBody(
    snapshot: WidgetSnapshot,
    openCalendarIntent: Intent,
    openTasksIntent: Intent,
    locale: Locale
) {
    val days = (0L..6L).map { snapshot.weekStart.plusDays(it) }
    val dayNameFmt = DateTimeFormatter.ofPattern("EEE", locale)

    LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
        items(days) { day ->
            val dayEvents = snapshot.events.filter { it.occursOn(day) }
            val dayTasks = snapshot.tasks.filter { it.dueDateOrNull() == day }
            val isToday = day == snapshot.today

            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(if (isToday) PillSurface else CardSurface)
                    .cornerRadius(10.dp)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
                    .clickable(actionStartActivity(openCalendarIntent)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = GlanceModifier.width(38.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = day.format(dayNameFmt).take(3).uppercase(locale),
                        style = TextStyle(
                            color = if (isToday) AccentIndigo else TextSecondary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = day.dayOfMonth.toString(),
                        style = TextStyle(
                            color = if (isToday) AccentIndigo else TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Spacer(modifier = GlanceModifier.width(6.dp))

                Column(modifier = GlanceModifier.defaultWeight()) {
                    val summary = when {
                        dayEvents.isNotEmpty() -> dayEvents.first().title +
                            if (dayEvents.size > 1) " (+${dayEvents.size - 1})" else ""
                        dayTasks.isNotEmpty() -> dayTasks.first().title
                        else -> "Livre"
                    }
                    Text(
                        text = summary,
                        style = TextStyle(
                            color = if (dayEvents.isEmpty() && dayTasks.isEmpty()) TextSecondary else TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (dayEvents.isNotEmpty() || dayTasks.isNotEmpty()) FontWeight.Medium else FontWeight.Normal
                        ),
                        maxLines = 1
                    )
                }

                val pendingCount = dayTasks.count { !it.isCompleted }
                if (pendingCount > 0) {
                    Box(
                        modifier = GlanceModifier
                            .background(AccentTeal)
                            .cornerRadius(8.dp)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .clickable(actionStartActivity(openTasksIntent))
                    ) {
                        Text(
                            text = "$pendingCount tar",
                            style = TextStyle(
                                color = TextOnAccent,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
            Spacer(modifier = GlanceModifier.height(4.dp))
        }
    }
}

@Composable
internal fun WidgetTaskRow(
    task: TaskEntity,
    openTasksIntent: Intent,
    showDueDate: Boolean = false,
    today: LocalDate = LocalDate.now()
) {
    val toggleAction = actionRunCallback<ToggleTaskCompletedAction>(
        actionParametersOf(
            WidgetActionParams.TASK_ID to task.id,
            WidgetActionParams.TARGET_COMPLETED to !task.isCompleted
        )
    )
    val priorityColor = Color(task.priority.colorHex)
    val isOverdue = task.isOverdue(today)

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(CardSurface)
            .cornerRadius(10.dp)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Check toggle hit box
        Box(
            modifier = GlanceModifier
                .width(22.dp)
                .height(22.dp)
                .background(
                    if (task.isCompleted) AccentIndigo else ColorProvider(day = Color.Transparent, night = Color.Transparent)
                )
                .cornerRadius(6.dp)
                .clickable(toggleAction),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (task.isCompleted) "✓" else "○",
                style = TextStyle(
                    color = if (task.isCompleted) TextOnAccent else ColorProvider(priorityColor, priorityColor),
                    fontSize = if (task.isCompleted) 13.sp else 16.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        Spacer(modifier = GlanceModifier.width(8.dp))

        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(actionStartActivity(openTasksIntent))
        ) {
            Text(
                text = task.title,
                style = TextStyle(
                    color = if (task.isCompleted) TextSecondary else TextPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                ),
                maxLines = 1
            )
            val dateLabel = if (showDueDate) {
                when (val due = task.dueDateOrNull()) {
                    null -> null
                    today -> "Hoje"
                    today.plusDays(1) -> "Amanhã"
                    else -> due.format(DateTimeFormatter.ofPattern("dd/MM"))
                }
            } else {
                null
            }
            val meta = listOfNotNull(
                dateLabel,
                task.dueTimeIso,
                if (isOverdue) "Atrasada" else task.category
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = TextStyle(
                        color = if (isOverdue && !task.isCompleted) {
                            ColorProvider(Color(0xFFE11D48), Color(0xFFFB7185))
                        } else {
                            TextSecondary
                        },
                        fontSize = 9.5.sp
                    ),
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = GlanceModifier.width(4.dp))
        Box(
            modifier = GlanceModifier
                .width(6.dp)
                .height(6.dp)
                .background(priorityColor)
                .cornerRadius(3.dp)
        ) {}
    }
}
