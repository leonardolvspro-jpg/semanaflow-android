package com.semanaflow.app.ui.calendar

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.semanaflow.app.SemanaFlowApp
import com.semanaflow.app.data.model.CalendarEvent
import com.semanaflow.app.data.model.DeviceCalendar
import com.semanaflow.app.data.model.TaskEntity
import com.semanaflow.app.widget.WidgetRefreshHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class WeeklyCalendarUiState(
    val weekStart: LocalDate = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
    val selectedDate: LocalDate = LocalDate.now(),
    val viewMode: String = "agenda", // "agenda" | "grid"
    val hasReadPermission: Boolean = false,
    val hasWritePermission: Boolean = false,
    val calendars: List<DeviceCalendar> = emptyList(),
    val selectedCalendarIds: Set<Long> = emptySet(),
    val events: List<CalendarEvent> = emptyList(),
    val tasks: List<TaskEntity> = emptyList(),
    val isLoading: Boolean = false,
    val feedbackMessage: String? = null
) {
    val weekDays: List<LocalDate>
        get() = (0L..6L).map { weekStart.plusDays(it) }

    val weekEnd: LocalDate
        get() = weekStart.plusDays(6)

    val writableCalendars: List<DeviceCalendar>
        get() = calendars.filter { it.canWrite }
}

class WeeklyCalendarViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SemanaFlowApp
    private val calendarRepo = app.calendarRepository
    private val taskRepo = app.taskRepository
    private val prefs = app.preferences

    private val _weekStart = MutableStateFlow(
        LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    )
    private val _selectedDate = MutableStateFlow(LocalDate.now())
    private val _calendars = MutableStateFlow<List<DeviceCalendar>>(emptyList())
    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _events = MutableStateFlow<List<CalendarEvent>>(emptyList())
    private val _isLoading = MutableStateFlow(false)
    private val _feedback = MutableStateFlow<String?>(null)
    private val _permissions = MutableStateFlow(
        calendarRepo.hasReadPermission() to calendarRepo.hasWritePermission()
    )

    val uiState: StateFlow<WeeklyCalendarUiState> = combine(
        _weekStart,
        _selectedDate,
        prefs.weeklyViewMode,
        _permissions,
        _calendars,
        _selectedIds,
        _events,
        taskRepo.observeAll(),
        _isLoading,
        _feedback
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val weekStart = values[0] as LocalDate
        val selectedDate = values[1] as LocalDate
        val viewMode = values[2] as String
        val perms = values[3] as Pair<Boolean, Boolean>
        @Suppress("UNCHECKED_CAST")
        val calendars = values[4] as List<DeviceCalendar>
        @Suppress("UNCHECKED_CAST")
        val selectedIds = values[5] as Set<Long>
        @Suppress("UNCHECKED_CAST")
        val events = values[6] as List<CalendarEvent>
        @Suppress("UNCHECKED_CAST")
        val tasks = values[7] as List<TaskEntity>
        val isLoading = values[8] as Boolean
        val feedback = values[9] as String?

        WeeklyCalendarUiState(
            weekStart = weekStart,
            selectedDate = selectedDate,
            viewMode = viewMode,
            hasReadPermission = perms.first,
            hasWritePermission = perms.second,
            calendars = calendars,
            selectedCalendarIds = selectedIds,
            events = events,
            tasks = tasks,
            isLoading = isLoading,
            feedbackMessage = feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WeeklyCalendarUiState()
    )

    init {
        refreshAll()
        viewModelScope.launch {
            calendarRepo.observeCalendarChanges().collect {
                loadEventsForCurrentWeek()
                WidgetRefreshHelper.refreshAll(app)
            }
        }
    }

    fun onPermissionsChanged() {
        _permissions.value = calendarRepo.hasReadPermission() to calendarRepo.hasWritePermission()
        refreshAll()
        viewModelScope.launch {
            WidgetRefreshHelper.refreshAll(app)
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _permissions.value = calendarRepo.hasReadPermission() to calendarRepo.hasWritePermission()
            if (!calendarRepo.hasReadPermission()) {
                _calendars.value = emptyList()
                _events.value = emptyList()
                return@launch
            }
            _isLoading.value = true
            val cals = calendarRepo.getCalendars()
            _calendars.value = cals
            val stored = prefs.selectedCalendarIds.first()
            val effectiveIds = if (stored == null) {
                val defaults = cals.filter { it.isVisible }.map { it.id }.toSet()
                    .ifEmpty { cals.map { it.id }.toSet() }
                prefs.setSelectedCalendarIds(defaults)
                defaults
            } else {
                stored
            }
            _selectedIds.value = effectiveIds
            _events.value = calendarRepo.getEvents(
                startDate = _weekStart.value,
                endDate = _weekStart.value.plusDays(6),
                allowedCalendarIds = effectiveIds
            )
            _isLoading.value = false
        }
    }

    private suspend fun loadEventsForCurrentWeek() {
        if (!calendarRepo.hasReadPermission()) {
            _events.value = emptyList()
            return
        }
        _isLoading.value = true
        val effectiveIds = _selectedIds.value.takeIf { _calendars.value.isNotEmpty() }
        _events.value = calendarRepo.getEvents(
            startDate = _weekStart.value,
            endDate = _weekStart.value.plusDays(6),
            allowedCalendarIds = effectiveIds
        )
        _isLoading.value = false
    }

    fun shiftWeek(deltaWeeks: Long) {
        val nextStart = _weekStart.value.plusWeeks(deltaWeeks)
        _weekStart.value = nextStart
        _selectedDate.value = if (LocalDate.now() in nextStart..nextStart.plusDays(6)) {
            LocalDate.now()
        } else {
            nextStart
        }
        viewModelScope.launch { loadEventsForCurrentWeek() }
    }

    fun goToToday() {
        val today = LocalDate.now()
        _weekStart.value = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        _selectedDate.value = today
        viewModelScope.launch { loadEventsForCurrentWeek() }
    }

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
        val start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        if (start != _weekStart.value) {
            _weekStart.value = start
            viewModelScope.launch { loadEventsForCurrentWeek() }
        }
    }

    fun setViewMode(mode: String) {
        viewModelScope.launch {
            prefs.setWeeklyViewMode(mode)
        }
    }

    fun applyCalendarFilter(ids: Set<Long>) {
        viewModelScope.launch {
            _selectedIds.value = ids
            prefs.setSelectedCalendarIds(ids)
            loadEventsForCurrentWeek()
            WidgetRefreshHelper.refreshAll(app)
        }
    }

    fun toggleTaskCompleted(task: TaskEntity) {
        viewModelScope.launch {
            taskRepo.setCompleted(task.id, !task.isCompleted)
        }
    }

    fun saveTask(task: TaskEntity) {
        viewModelScope.launch {
            if (task.id == 0L) {
                taskRepo.create(task)
            } else {
                taskRepo.update(task)
            }
        }
    }

    fun deleteTask(task: TaskEntity) {
        viewModelScope.launch {
            taskRepo.deleteById(task.id)
        }
    }

    fun createEvent(
        calendarId: Long,
        title: String,
        description: String,
        location: String,
        date: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        allDay: Boolean
    ) {
        viewModelScope.launch {
            val (startMillis, endMillis) = if (allDay) {
                val utc = ZoneId.of("UTC")
                date.atStartOfDay(utc).toInstant().toEpochMilli() to
                    date.plusDays(1).atStartOfDay(utc).toInstant().toEpochMilli()
            } else {
                val zone = ZoneId.systemDefault()
                val startDt = LocalDateTime.of(date, startTime).atZone(zone)
                var endDt = LocalDateTime.of(date, endTime).atZone(zone)
                if (!endDt.isAfter(startDt)) endDt = startDt.plusHours(1)
                startDt.toInstant().toEpochMilli() to endDt.toInstant().toEpochMilli()
            }

            val result = calendarRepo.createEvent(
                calendarId = calendarId,
                title = title,
                description = description,
                location = location,
                startMillis = startMillis,
                endMillis = endMillis,
                allDay = allDay
            )
            result.fold(
                onSuccess = {
                    _feedback.value = "Compromisso salvo na agenda!"
                    loadEventsForCurrentWeek()
                    WidgetRefreshHelper.refreshAll(app)
                },
                onFailure = { ex ->
                    _feedback.value = ex.message ?: "Não foi possível criar o evento."
                }
            )
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }
}
