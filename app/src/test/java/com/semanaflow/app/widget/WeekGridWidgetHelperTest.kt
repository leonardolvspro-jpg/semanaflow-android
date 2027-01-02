package com.semanaflow.app.widget

import com.semanaflow.app.data.model.CalendarEvent
import com.semanaflow.app.data.model.TaskEntity
import com.semanaflow.app.data.model.TaskPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

class WeekGridWidgetHelperTest {

    @Test
    fun modeCycleIncludesWeekGridMonthGridAndCombo() {
        assertEquals(WidgetStateKeys.MODE_WEEK, WidgetStateKeys.nextMode(WidgetStateKeys.MODE_TODAY))
        assertEquals(WidgetStateKeys.MODE_WEEK_GRID, WidgetStateKeys.nextMode(WidgetStateKeys.MODE_WEEK))
        assertEquals(WidgetStateKeys.MODE_MONTH_GRID, WidgetStateKeys.nextMode(WidgetStateKeys.MODE_WEEK_GRID))
        assertEquals(WidgetStateKeys.MODE_WEEK_COMBO, WidgetStateKeys.nextMode(WidgetStateKeys.MODE_MONTH_GRID))
        assertEquals(WidgetStateKeys.MODE_TODAY, WidgetStateKeys.nextMode(WidgetStateKeys.MODE_WEEK_COMBO))
        assertEquals(WidgetStateKeys.MODE_WEEK_GRID, WidgetStateKeys.nextMode(WidgetStateKeys.MODE_TASKS_ONLY))

        assertTrue(WidgetStateKeys.isWeekMode(WidgetStateKeys.MODE_WEEK))
        assertTrue(WidgetStateKeys.isWeekMode(WidgetStateKeys.MODE_WEEK_GRID))
        assertTrue(WidgetStateKeys.isWeekMode(WidgetStateKeys.MODE_WEEK_COMBO))
        assertFalse(WidgetStateKeys.isWeekMode(WidgetStateKeys.MODE_MONTH_GRID))
        assertTrue(WidgetStateKeys.isMonthMode(WidgetStateKeys.MODE_MONTH_GRID))
        assertTrue(WidgetStateKeys.isCalendarGridMode(WidgetStateKeys.MODE_MONTH_GRID))
        assertFalse(WidgetStateKeys.isCalendarGridMode(WidgetStateKeys.MODE_TASKS_ONLY))
    }

    @Test
    fun computesVisibleDaysAndStartDayCorrectly() {
        val ref = LocalDate.of(2026, 12, 23) // Wednesday
        val monStart = computeWeekStart(ref, 0, startOnSunday = false, showWeekends = true)
        assertEquals(LocalDate.of(2026, 12, 21), monStart)
        assertEquals(7, computeVisibleWeekDays(monStart, showWeekends = true).size)

        val sunStart = computeWeekStart(ref, 0, startOnSunday = true, showWeekends = true)
        assertEquals(LocalDate.of(2026, 12, 20), sunStart)

        val weekdaysOnlyStart = computeWeekStart(ref, 0, startOnSunday = true, showWeekends = false)
        assertEquals(LocalDate.of(2026, 12, 21), weekdaysOnlyStart)
        val weekdaysOnly = computeVisibleWeekDays(weekdaysOnlyStart, showWeekends = false)
        assertEquals(5, weekdaysOnly.size)
        assertEquals(DayOfWeek.MONDAY, weekdaysOnly.first().dayOfWeek)
        assertEquals(DayOfWeek.FRIDAY, weekdaysOnly.last().dayOfWeek)
    }

    @Test
    fun computesMonthWeeksForSevenAndFiveColumns() {
        val dec2026 = YearMonth.of(2026, 12)
        val weeksMon = computeMonthWeeks(dec2026, startOnSunday = false, showWeekends = true)
        assertTrue(weeksMon.size in 4..6)
        assertEquals(7, weeksMon.first().size)
        assertEquals(DayOfWeek.MONDAY, weeksMon.first().first().dayOfWeek)
        assertTrue(weeksMon.flatten().contains(LocalDate.of(2026, 12, 1)))
        assertTrue(weeksMon.flatten().contains(LocalDate.of(2026, 12, 31)))

        val weeksNoWeekend = computeMonthWeeks(dec2026, startOnSunday = false, showWeekends = false)
        assertTrue(weeksNoWeekend.all { it.size == 5 })
        assertTrue(weeksNoWeekend.flatten().none { it.dayOfWeek == DayOfWeek.SATURDAY || it.dayOfWeek == DayOfWeek.SUNDAY })
    }

    @Test
    fun parsesWidgetSettingsEnumsWithSafeDefaults() {
        assertEquals(WidgetHeaderColor.INDIGO, WidgetHeaderColor.fromKey("indigo"))
        assertEquals(WidgetHeaderColor.SLATE, WidgetHeaderColor.fromKey("unknown"))
        assertEquals(WidgetThemeMode.DARK, WidgetThemeMode.fromKey("dark"))
        assertEquals(WidgetThemeMode.SYSTEM, WidgetThemeMode.fromKey(null))
        assertEquals(WidgetFontScale.LARGE, WidgetFontScale.fromKey("large"))
        assertEquals(WidgetFontScale.NORMAL, WidgetFontScale.fromKey("missing"))
    }

    @Test
    fun taskFilterCyclesAndFormatsLabels() {
        assertEquals(WidgetStateKeys.TASK_FILTER_TODAY, WidgetStateKeys.nextTaskFilter(WidgetStateKeys.TASK_FILTER_ALL))
        assertEquals(WidgetStateKeys.TASK_FILTER_WEEK, WidgetStateKeys.nextTaskFilter(WidgetStateKeys.TASK_FILTER_TODAY))
        assertEquals(WidgetStateKeys.TASK_FILTER_ALL, WidgetStateKeys.nextTaskFilter(WidgetStateKeys.TASK_FILTER_WEEK))
        assertEquals("Todas", WidgetStateKeys.taskFilterLabel(WidgetStateKeys.TASK_FILTER_ALL))
        assertEquals("Hoje", WidgetStateKeys.taskFilterLabel(WidgetStateKeys.TASK_FILTER_TODAY))
        assertEquals("Semana", WidgetStateKeys.taskFilterLabel(WidgetStateKeys.TASK_FILTER_WEEK))
    }

    @Test
    fun resolvesGridCellsWithOverflowBadge() {
        val items = (1..5).map { WeekGridItem("Ev $it", 0xFF0B8043.toInt(), false) }
        assertEquals(GridCellContent.Item(items[0]), resolveGridCell(items, 0, 3))
        assertEquals(GridCellContent.Item(items[1]), resolveGridCell(items, 1, 3))
        assertEquals(GridCellContent.Overflow(3), resolveGridCell(items, 2, 3))

        val fewItems = items.take(2)
        assertEquals(GridCellContent.Item(fewItems[0]), resolveGridCell(fewItems, 0, 3))
        assertEquals(GridCellContent.Item(fewItems[1]), resolveGridCell(fewItems, 1, 3))
        assertEquals(GridCellContent.Empty, resolveGridCell(fewItems, 2, 3))
    }

    @Test
    fun filtersAndSortsPanelTasksByFilterMode() {
        val today = LocalDate.of(2026, 12, 26)
        val weekStart = LocalDate.of(2026, 12, 21)
        val weekEnd = LocalDate.of(2026, 12, 27)

        val overdue = TaskEntity(id = 1, title = "Atrasada", dueDateIso = "2026-12-20", priority = TaskPriority.LOW)
        val forToday = TaskEntity(id = 2, title = "Hoje", dueDateIso = "2026-12-26", priority = TaskPriority.HIGH)
        val forWeek = TaskEntity(id = 3, title = "Semana", dueDateIso = "2026-12-27", priority = TaskPriority.MEDIUM)
        val nextWeek = TaskEntity(id = 4, title = "Próxima", dueDateIso = "2026-12-30", priority = TaskPriority.URGENT)
        val undated = TaskEntity(id = 5, title = "Sem data", dueDateIso = null, priority = TaskPriority.MEDIUM)
        val done = TaskEntity(id = 6, title = "Feita", dueDateIso = "2026-12-26", isCompleted = true)
        val all = listOf(done, nextWeek, undated, forWeek, forToday, overdue)

        val todayList = filterTasksForPanel(all, WidgetStateKeys.TASK_FILTER_TODAY, today, weekStart, weekEnd)
        assertEquals(listOf(1L, 2L, 5L, 6L), todayList.map { it.id })

        val weekList = filterTasksForPanel(all, WidgetStateKeys.TASK_FILTER_WEEK, today, weekStart, weekEnd)
        assertEquals(listOf(2L, 3L, 6L), weekList.map { it.id })

        val allList = filterTasksForPanel(all, WidgetStateKeys.TASK_FILTER_ALL, today, weekStart, weekEnd)
        assertEquals(1L, allList.first().id) // overdue pending first
        assertEquals(6L, allList.last().id)  // completed last
    }

    @Test
    fun formatsRangesAndMonthTitlesInPortuguese() {
        val ptBr = Locale("pt", "BR")
        assertEquals(
            "21 – 27 de dezembro",
            formatWeekGridRange(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27), ptBr)
        )
        assertEquals(
            "21–27 dez",
            formatWeekGridRange(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27), ptBr, compact = true)
        )
        assertEquals(
            "28 dez – 3 jan",
            formatWeekGridRange(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3), ptBr)
        )
        assertEquals(
            "Dezembro 2026",
            formatMonthTitle(YearMonth.of(2026, 12), ptBr)
        )
    }

    @Test
    fun formatsPortugueseWeekdayAbbreviations() {
        assertEquals("SEG.", weekdayAbbrevPt(DayOfWeek.MONDAY))
        assertEquals("TER.", weekdayAbbrevPt(DayOfWeek.TUESDAY))
        assertEquals("QUA.", weekdayAbbrevPt(DayOfWeek.WEDNESDAY))
        assertEquals("QUI.", weekdayAbbrevPt(DayOfWeek.THURSDAY))
        assertEquals("SEX.", weekdayAbbrevPt(DayOfWeek.FRIDAY))
        assertEquals("SÁB.", weekdayAbbrevPt(DayOfWeek.SATURDAY))
        assertEquals("DOM.", weekdayAbbrevPt(DayOfWeek.SUNDAY))
    }

    @Test
    fun detectsRedDaysForSundaysAndHolidayCalendars() {
        val sunday = LocalDate.of(2026, 12, 27)
        val thursday = LocalDate.of(2026, 12, 24)
        val holidayEvent = sampleEvent(
            title = "Véspera de Natal",
            calendarName = "Feriados no Brasil",
            allDay = true
        )
        val normalEvent = sampleEvent(
            title = "Reunião",
            calendarName = "Trabalho",
            allDay = false
        )

        assertTrue(isRedDay(sunday, emptyList()))
        assertTrue(isRedDay(thursday, listOf(holidayEvent)))
        assertFalse(isRedDay(thursday, listOf(normalEvent)))
    }

    @Test
    fun computesContrastForEventPillColors() {
        assertTrue(isDarkColor(0xFF0B8043.toInt()))   // Google Calendar dark green
        assertTrue(isDarkColor(0xFF039BE5.toInt()))   // Bright blue
        assertTrue(isDarkColor(0xFF7986CB.toInt()))   // Periwinkle
        assertFalse(isDarkColor(0xFFFDE047.toInt()))  // Light yellow
    }

    @Test
    fun buildsCombinedItemsWithEventsFirstThenTasks() {
        val event = sampleEvent(title = "Natal", calendarName = "Feriados", allDay = true)
        val task = TaskEntity(
            id = 7,
            title = "Enviar relatório",
            priority = TaskPriority.HIGH,
            isCompleted = false
        )

        val items = buildDayGridItems(listOf(event), listOf(task))
        assertEquals(2, items.size)
        assertFalse(items[0].isTask)
        assertEquals("Natal", items[0].title)
        assertTrue(items[1].isTask)
        assertEquals("Enviar relatório", items[1].title)
    }

    private fun sampleEvent(
        title: String,
        calendarName: String,
        allDay: Boolean
    ) = CalendarEvent(
        id = 1L,
        eventId = 1L,
        calendarId = 1L,
        calendarName = calendarName,
        accountName = "user@gmail.com",
        title = title,
        description = "",
        location = "",
        startMillis = 0L,
        endMillis = 0L,
        allDay = allDay,
        colorInt = 0xFF0B8043.toInt(),
        isGoogleCalendar = true
    )
}
