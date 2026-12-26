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
import java.util.Locale

class WeekGridWidgetHelperTest {

    @Test
    fun modeCycleIncludesWeekGrid() {
        assertEquals(WidgetStateKeys.MODE_WEEK, WidgetStateKeys.nextMode(WidgetStateKeys.MODE_TODAY))
        assertEquals(WidgetStateKeys.MODE_WEEK_GRID, WidgetStateKeys.nextMode(WidgetStateKeys.MODE_WEEK))
        assertEquals(WidgetStateKeys.MODE_TODAY, WidgetStateKeys.nextMode(WidgetStateKeys.MODE_WEEK_GRID))
        assertTrue(WidgetStateKeys.isWeekMode(WidgetStateKeys.MODE_WEEK))
        assertTrue(WidgetStateKeys.isWeekMode(WidgetStateKeys.MODE_WEEK_GRID))
        assertFalse(WidgetStateKeys.isWeekMode(WidgetStateKeys.MODE_TODAY))
    }

    @Test
    fun formatsSameMonthAndCrossMonthRangesInPortuguese() {
        val ptBr = Locale("pt", "BR")
        assertEquals(
            "21 – 27 de dezembro",
            formatWeekGridRange(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27), ptBr)
        )
        assertEquals(
            "28 dez – 3 jan",
            formatWeekGridRange(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3), ptBr)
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
