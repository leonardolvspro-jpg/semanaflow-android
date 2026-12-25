package com.semanaflow.app.ui.calendar

import android.Manifest
import android.content.Intent
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.semanaflow.app.data.model.CalendarEvent
import com.semanaflow.app.data.model.TaskEntity
import com.semanaflow.app.ui.components.CalendarFilterSheet
import com.semanaflow.app.ui.components.CategoryPill
import com.semanaflow.app.ui.components.EventDetailSheet
import com.semanaflow.app.ui.components.EventEditorSheet
import com.semanaflow.app.ui.components.TaskCheckButton
import com.semanaflow.app.ui.components.TaskEditorSheet
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun WeeklyCalendarScreen(
    viewModel: WeeklyCalendarViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val ptBr = remember { Locale("pt", "BR") }
    val monthFmt = remember { DateTimeFormatter.ofPattern("MMMM 'de' yyyy", ptBr) }
    val dayShortFmt = remember { DateTimeFormatter.ofPattern("EEE", ptBr) }

    var showFilterSheet by remember { mutableStateOf(false) }
    var showCreateEventSheet by remember { mutableStateOf(false) }
    var selectedEvent by remember { mutableStateOf<CalendarEvent?>(null) }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onPermissionsChanged()
    }

    LaunchedEffect(state.feedbackMessage) {
        state.feedbackMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearFeedback()
        }
    }

    val monthTitle = remember(state.weekStart, state.weekEnd) {
        val m1 = state.weekStart.format(monthFmt)
        val m2 = state.weekEnd.format(monthFmt)
        if (m1 == m2) m1.replaceFirstChar { it.uppercase() }
        else "${state.weekStart.format(DateTimeFormatter.ofPattern("MMM", ptBr))} – ${m2}".replaceFirstChar { it.uppercase() }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    if (state.hasWritePermission && state.writableCalendars.isNotEmpty()) {
                        showCreateEventSheet = true
                    } else if (!state.hasReadPermission || !state.hasWritePermission) {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_CALENDAR,
                                Manifest.permission.WRITE_CALENDAR
                            )
                        )
                    } else {
                        val intent = Intent(Intent.ACTION_INSERT).apply {
                            data = CalendarContract.Events.CONTENT_URI
                        }
                        runCatching { context.startActivity(intent) }
                    }
                },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Novo evento") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = monthTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.hasReadPermission) {
                            "${state.events.size} compromissos nesta semana"
                        } else {
                            "Google Agenda não conectado"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = { viewModel.refreshAll() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Atualizar agenda")
                }
                IconButton(onClick = { showFilterSheet = true }) {
                    Icon(Icons.Rounded.FilterList, contentDescription = "Filtrar agendas")
                }
                FilledTonalIconButton(
                    onClick = {
                        viewModel.setViewMode(if (state.viewMode == "agenda") "grid" else "agenda")
                    }
                ) {
                    Icon(
                        imageVector = if (state.viewMode == "agenda") Icons.Rounded.GridView else Icons.Rounded.ViewAgenda,
                        contentDescription = "Alternar visualização"
                    )
                }
            }

            // Week navigation strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { viewModel.shiftWeek(-1) }) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Semana anterior")
                }
                TextButton(onClick = { viewModel.goToToday() }) {
                    Icon(Icons.Rounded.Today, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Hoje")
                }
                IconButton(onClick = { viewModel.shiftWeek(1) }) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Próxima semana")
                }
            }

            // 7-day strip (Seg–Dom)
            val today = LocalDate.now()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                state.weekDays.forEach { day ->
                    val isToday = day == today
                    val isSelected = day == state.selectedDate
                    val dayEventCount = state.events.count { it.occursOn(day) }
                    val dayTaskCount = state.tasks.count { !it.isCompleted && it.dueDateOrNull() == day }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isToday -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surface
                                }
                            )
                            .clickable { viewModel.selectDate(day) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = day.format(dayShortFmt).take(3).uppercase(ptBr),
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = day.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (dayEventCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.primary
                                        )
                                )
                            }
                            if (dayTaskCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) Color(0xFF99F6E4)
                                            else MaterialTheme.colorScheme.secondary
                                        )
                                )
                            }
                            if (dayEventCount == 0 && dayTaskCount == 0) {
                                Spacer(modifier = Modifier.size(5.dp))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Permission Banner if not connected yet
            if (!state.hasReadPermission) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Conectar Google Agenda",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Permita acesso ao calendário do aparelho para puxar automaticamente seus compromissos do Google.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.READ_CALENDAR,
                                            Manifest.permission.WRITE_CALENDAR
                                        )
                                    )
                                }
                            ) {
                                Text("Permitir acesso")
                            }
                        }
                    }
                }
            }

            if (state.isLoading) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }

            if (state.viewMode == "grid") {
                WeeklyGridView(
                    weekDays = state.weekDays,
                    selectedDate = state.selectedDate,
                    events = state.events,
                    onEventClick = { selectedEvent = it },
                    modifier = Modifier.weight(1f)
                )
            } else {
                WeeklyAgendaView(
                    weekDays = state.weekDays,
                    selectedDate = state.selectedDate,
                    events = state.events,
                    tasks = state.tasks,
                    onEventClick = { selectedEvent = it },
                    onToggleTask = { viewModel.toggleTaskCompleted(it) },
                    onTaskClick = { editingTask = it },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showFilterSheet) {
        CalendarFilterSheet(
            calendars = state.calendars,
            selectedIds = state.selectedCalendarIds,
            onDismiss = { showFilterSheet = false },
            onApply = { viewModel.applyCalendarFilter(it) }
        )
    }

    if (showCreateEventSheet) {
        EventEditorSheet(
            writableCalendars = state.writableCalendars,
            defaultDate = state.selectedDate,
            onDismiss = { showCreateEventSheet = false },
            onCreateEvent = { calId, title, desc, loc, date, start, end, allDay ->
                viewModel.createEvent(calId, title, desc, loc, date, start, end, allDay)
            }
        )
    }

    selectedEvent?.let { event ->
        EventDetailSheet(
            event = event,
            onDismiss = { selectedEvent = null }
        )
    }

    editingTask?.let { task ->
        TaskEditorSheet(
            initialTask = task,
            onDismiss = { editingTask = null },
            onSave = { viewModel.saveTask(it) },
            onDelete = { viewModel.deleteTask(it) }
        )
    }
}

@Composable
private fun WeeklyAgendaView(
    weekDays: List<LocalDate>,
    selectedDate: LocalDate,
    events: List<CalendarEvent>,
    tasks: List<TaskEntity>,
    onEventClick: (CalendarEvent) -> Unit,
    onToggleTask: (TaskEntity) -> Unit,
    onTaskClick: (TaskEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val ptBr = remember { Locale("pt", "BR") }
    val dayHeaderFmt = remember { DateTimeFormatter.ofPattern("EEEE, d 'de' MMM", ptBr) }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val today = LocalDate.now()

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(weekDays, key = { it.toString() }) { day ->
            val dayEvents = events.filter { it.occursOn(day) }
            val dayTasks = tasks.filter { it.dueDateOrNull() == day }
            val isToday = day == today
            val isSelected = day == selectedDate

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = if (isSelected) 2.dp else 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isSelected) Modifier.border(
                            width = 1.5.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(16.dp)
                        ) else Modifier
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = day.format(dayHeaderFmt).replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            if (isToday) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "HOJE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${dayEvents.size} ev · ${dayTasks.size} tar",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (dayEvents.isEmpty() && dayTasks.isEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Dia livre",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        dayEvents.forEach { event ->
                            val color = Color(event.colorInt)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(color.copy(alpha = 0.10f))
                                    .clickable { onEventClick(event) }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(color)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = event.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = if (event.allDay) "Dia inteiro"
                                            else "${event.startZoned().format(timeFmt)} – ${event.endZoned().format(timeFmt)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (event.location.isNotBlank()) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Icon(
                                                imageVector = Icons.Rounded.LocationOn,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = event.location,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        dayTasks.forEach { task ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .clickable { onTaskClick(task) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TaskCheckButton(
                                    checked = task.isCompleted,
                                    priority = task.priority,
                                    onToggle = { onToggleTask(task) }
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                        color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    task.dueTimeIso?.let {
                                        Text(
                                            text = "Tarefa · $it",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                CategoryPill(task.category)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyGridView(
    weekDays: List<LocalDate>,
    selectedDate: LocalDate,
    events: List<CalendarEvent>,
    onEventClick: (CalendarEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val hourHeight = 56.dp
    val dayColWidth = 96.dp
    val timeAxisWidth = 48.dp
    val hours = (6..23).toList()
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val ptBr = remember { Locale("pt", "BR") }
    val dayShortFmt = remember { DateTimeFormatter.ofPattern("EEE", ptBr) }
    val now = LocalTime.now()
    val today = LocalDate.now()

    Column(modifier = modifier.fillMaxWidth()) {
        // Horizontal header with days
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .horizontalScroll(hScroll)
                .padding(vertical = 6.dp)
        ) {
            Spacer(modifier = Modifier.width(timeAxisWidth))
            weekDays.forEach { day ->
                val isToday = day == today
                val isSelected = day == selectedDate
                Column(
                    modifier = Modifier.width(dayColWidth),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = day.format(dayShortFmt).take(3).uppercase(ptBr),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = day.dayOfMonth.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        HorizontalDivider()

        // Scrollable grid body
        Box(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(vScroll)
                .horizontalScroll(hScroll)
                .padding(bottom = 80.dp)
        ) {
            val totalHeight = hourHeight * hours.size
            Row(modifier = Modifier.height(totalHeight)) {
                // Time axis
                Column(modifier = Modifier.width(timeAxisWidth)) {
                    hours.forEach { hour ->
                        Box(
                            modifier = Modifier
                                .height(hourHeight)
                                .fillMaxWidth()
                                .padding(end = 6.dp),
                            contentAlignment = Alignment.TopEnd
                        ) {
                            Text(
                                text = "%02d:00".format(hour),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Day columns
                weekDays.forEach { day ->
                    val dayTimedEvents = events.filter { !it.allDay && it.occursOn(day) }
                    val isToday = day == today

                    Box(
                        modifier = Modifier
                            .width(dayColWidth)
                            .height(totalHeight)
                            .border(
                                width = 0.5.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            )
                            .background(
                                if (isToday) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.16f)
                                else Color.Transparent
                            )
                    ) {
                        Column {
                            hours.forEach { _ ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(hourHeight)
                                        .border(
                                            width = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
                                        )
                                )
                            }
                        }

                        // Current time line
                        if (isToday && now.hour in 6..23) {
                            val minutesSince6 = (now.hour - 6) * 60 + now.minute
                            val topOffset = hourHeight * (minutesSince6 / 60f)
                            Box(
                                modifier = Modifier
                                    .offset(y = topOffset)
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(MaterialTheme.colorScheme.error)
                            )
                        }

                        // Positioned event blocks
                        dayTimedEvents.forEach { ev ->
                            val start = ev.startZoned()
                            val end = ev.endZoned()
                            val startMin = ((start.hour - 6) * 60 + start.minute).coerceIn(0, hours.size * 60 - 15)
                            val durationMin = (((ev.endMillis - ev.startMillis) / 60_000L).toInt())
                                .coerceIn(30, hours.size * 60 - startMin)
                            val topDp = hourHeight * (startMin / 60f)
                            val heightDp = (hourHeight * (durationMin / 60f)).coerceAtLeast(28.dp)
                            val color = Color(ev.colorInt)

                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .offset(y = topDp)
                                    .fillMaxWidth()
                                    .height(heightDp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(color.copy(alpha = 0.88f))
                                    .clickable { onEventClick(ev) }
                                    .padding(horizontal = 5.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = ev.title,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
