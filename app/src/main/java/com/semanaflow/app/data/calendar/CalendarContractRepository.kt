package com.semanaflow.app.data.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.semanaflow.app.data.model.CalendarEvent
import com.semanaflow.app.data.model.DeviceCalendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

interface CalendarDataSource {
    fun hasReadPermission(): Boolean
    fun hasWritePermission(): Boolean
    suspend fun getCalendars(): List<DeviceCalendar>
    suspend fun getEvents(
        startDate: LocalDate,
        endDate: LocalDate,
        allowedCalendarIds: Set<Long>? = null
    ): List<CalendarEvent>
    suspend fun createEvent(
        calendarId: Long,
        title: String,
        description: String,
        location: String,
        startMillis: Long,
        endMillis: Long,
        allDay: Boolean
    ): Result<Long>
}

class CalendarContractRepository(
    private val context: Context
) : CalendarDataSource {

    override fun hasReadPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun hasWritePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun observeCalendarChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        try {
            if (hasReadPermission()) {
                context.contentResolver.registerContentObserver(
                    CalendarContract.Events.CONTENT_URI,
                    true,
                    observer
                )
            }
        } catch (_: SecurityException) {
            // Permission revoked while registering
        }
        awaitClose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }

    override suspend fun getCalendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) return@withContext emptyList()

        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.VISIBLE,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
        )

        val result = mutableListOf<DeviceCalendar>()
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                null,
                null,
                "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                val accountNameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
                val accountTypeIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
                val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)
                val visibleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.VISIBLE)
                val primaryIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)
                val accessIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)

                while (cursor.moveToNext()) {
                    val access = cursor.getInt(accessIdx)
                    result += DeviceCalendar(
                        id = cursor.getLong(idIdx),
                        displayName = cursor.getString(nameIdx).orEmpty().ifBlank { "Agenda" },
                        accountName = cursor.getString(accountNameIdx).orEmpty(),
                        accountType = cursor.getString(accountTypeIdx).orEmpty(),
                        colorInt = cursor.getInt(colorIdx).let { if (it == 0) 0xFF4F46E5.toInt() else it },
                        isVisible = cursor.getInt(visibleIdx) == 1,
                        isPrimary = cursor.getInt(primaryIdx) == 1,
                        canWrite = access >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR
                    )
                }
            }
        }
        result.sortedWith(
            compareByDescending<DeviceCalendar> { it.isGoogleAccount }
                .thenByDescending { it.isPrimary }
                .thenBy { it.displayName.lowercase() }
        )
    }

    override suspend fun getEvents(
        startDate: LocalDate,
        endDate: LocalDate,
        allowedCalendarIds: Set<Long>?
    ): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) return@withContext emptyList()
        if (allowedCalendarIds != null && allowedCalendarIds.isEmpty()) return@withContext emptyList()

        val zone = ZoneId.systemDefault()
        // Query with a 1-day UTC cushion so all-day events across timezones are never missed
        val queryStartMillis = startDate.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val queryEndMillis = endDate.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()

        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, queryStartMillis)
        ContentUris.appendId(builder, queryEndMillis)

        val calendarsById = getCalendars().associateBy { it.id }

        val projection = arrayOf(
            CalendarContract.Instances._ID,
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR
        )

        val selectionParts = mutableListOf<String>()
        val selectionArgs = mutableListOf<String>()
        if (allowedCalendarIds != null) {
            val placeholders = allowedCalendarIds.joinToString(",") { "?" }
            selectionParts += "${CalendarContract.Instances.CALENDAR_ID} IN ($placeholders)"
            allowedCalendarIds.forEach { selectionArgs += it.toString() }
        } else {
            selectionParts += "${CalendarContract.Instances.VISIBLE} = 1"
        }

        val events = mutableListOf<CalendarEvent>()
        runCatching {
            context.contentResolver.query(
                builder.build(),
                projection,
                selectionParts.joinToString(" AND ").ifBlank { null },
                selectionArgs.toTypedArray().ifEmpty { null },
                "${CalendarContract.Instances.BEGIN} ASC, ${CalendarContract.Instances.TITLE} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances._ID)
                val eventIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                val calIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
                val calNameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)
                val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val descIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DESCRIPTION)
                val locIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_LOCATION)
                val beginIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DISPLAY_COLOR)

                while (cursor.moveToNext()) {
                    val calId = cursor.getLong(calIdIdx)
                    val calMeta = calendarsById[calId]
                    val accName = calMeta?.accountName.orEmpty()
                    val allDay = cursor.getInt(allDayIdx) == 1
                    val event = CalendarEvent(
                        id = cursor.getLong(idIdx),
                        eventId = cursor.getLong(eventIdIdx),
                        calendarId = calId,
                        calendarName = cursor.getString(calNameIdx).orEmpty()
                            .ifBlank { calMeta?.displayName ?: "Agenda" },
                        accountName = accName,
                        title = cursor.getString(titleIdx).orEmpty().ifBlank { "(Sem título)" },
                        description = cursor.getString(descIdx).orEmpty(),
                        location = cursor.getString(locIdx).orEmpty(),
                        startMillis = cursor.getLong(beginIdx),
                        endMillis = cursor.getLong(endIdx),
                        allDay = allDay,
                        colorInt = cursor.getInt(colorIdx).let {
                            if (it == 0) (calMeta?.colorInt ?: 0xFF4F46E5.toInt()) else it
                        },
                        isGoogleCalendar = calMeta?.isGoogleAccount == true ||
                            accName.contains("@gmail.com", ignoreCase = true)
                    )
                    val evStart = event.startLocalDate(zone)
                    val evEnd = event.endLocalDateInclusive(zone)
                    if (!evEnd.isBefore(startDate) && !evStart.isAfter(endDate)) {
                        events += event
                    }
                }
            }
        }
        events.sortedWith(compareByDescending<CalendarEvent> { it.allDay }.thenBy { it.startMillis })
    }

    override suspend fun createEvent(
        calendarId: Long,
        title: String,
        description: String,
        location: String,
        startMillis: Long,
        endMillis: Long,
        allDay: Boolean
    ): Result<Long> = withContext(Dispatchers.IO) {
        if (!hasWritePermission()) {
            return@withContext Result.failure(
                SecurityException("Permissão WRITE_CALENDAR não concedida.")
            )
        }
        runCatching {
            val tzId = if (allDay) "UTC" else TimeZone.getDefault().id
            val values = ContentValues().apply {
                put(CalendarContract.Events.DTSTART, startMillis)
                put(CalendarContract.Events.DTEND, endMillis.coerceAtLeast(startMillis + if (allDay) 86_400_000L else 1_800_000L))
                put(CalendarContract.Events.TITLE, title.trim())
                put(CalendarContract.Events.DESCRIPTION, description.trim())
                put(CalendarContract.Events.EVENT_LOCATION, location.trim())
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.EVENT_TIMEZONE, tzId)
                put(CalendarContract.Events.ALL_DAY, if (allDay) 1 else 0)
            }
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                ?: error("Falha ao inserir evento na agenda.")
            uri.lastPathSegment?.toLongOrNull() ?: error("ID de evento inválido retornado.")
        }
    }

    suspend fun deleteEvent(eventId: Long): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!hasWritePermission()) {
            return@withContext Result.failure(
                SecurityException("Permissão WRITE_CALENDAR não concedida.")
            )
        }
        runCatching {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            val rows = context.contentResolver.delete(uri, null, null)
            rows > 0
        }
    }
}
