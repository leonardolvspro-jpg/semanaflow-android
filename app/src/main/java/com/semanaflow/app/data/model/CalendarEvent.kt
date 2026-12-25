package com.semanaflow.app.data.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

data class CalendarEvent(
    val id: Long,
    val eventId: Long,
    val calendarId: Long,
    val calendarName: String,
    val accountName: String,
    val title: String,
    val description: String,
    val location: String,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
    val colorInt: Int,
    val isGoogleCalendar: Boolean
) {
    fun startZoned(zoneId: ZoneId = ZoneId.systemDefault()): ZonedDateTime =
        Instant.ofEpochMilli(startMillis).atZone(
            if (allDay) ZoneId.of("UTC") else zoneId
        )

    fun endZoned(zoneId: ZoneId = ZoneId.systemDefault()): ZonedDateTime =
        Instant.ofEpochMilli(endMillis).atZone(
            if (allDay) ZoneId.of("UTC") else zoneId
        )

    fun startLocalDate(zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        startZoned(zoneId).toLocalDate()

    fun endLocalDateInclusive(zoneId: ZoneId = ZoneId.systemDefault()): LocalDate {
        val end = endZoned(zoneId)
        return if (allDay) {
            // CalendarContract all-day events use exclusive UTC midnight end
            end.toLocalDate().minusDays(1).coerceAtLeast(startLocalDate(zoneId))
        } else {
            val endDate = end.toLocalDate()
            if (end.hour == 0 && end.minute == 0 && endDate.isAfter(startLocalDate(zoneId))) {
                endDate.minusDays(1)
            } else {
                endDate
            }
        }
    }

    fun occursOn(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Boolean {
        val start = startLocalDate(zoneId)
        val end = endLocalDateInclusive(zoneId)
        return !date.isBefore(start) && !date.isAfter(end)
    }
}
