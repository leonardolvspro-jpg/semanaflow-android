package com.semanaflow.app

import com.semanaflow.app.data.calendar.CalendarDataSource
import com.semanaflow.app.data.model.CalendarEvent
import com.semanaflow.app.data.model.DeviceCalendar
import com.semanaflow.app.data.model.TaskEntity
import com.semanaflow.app.data.model.TaskPriority
import com.semanaflow.app.data.repository.TaskDataSource
import com.semanaflow.app.mcp.McpProtocolHandler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class McpProtocolHandlerTest {

    private class FakeCalendarSource : CalendarDataSource {
        var readPerm = true
        var writePerm = true
        val events = mutableListOf<CalendarEvent>()
        val calendars = listOf(
            DeviceCalendar(1L, "Pessoal", "user@gmail.com", "com.google", 0xFF4F46E5.toInt(), true, true, true)
        )

        override fun hasReadPermission(): Boolean = readPerm
        override fun hasWritePermission(): Boolean = writePerm
        override suspend fun getCalendars(): List<DeviceCalendar> = calendars
        override suspend fun getEvents(
            startDate: LocalDate,
            endDate: LocalDate,
            allowedCalendarIds: Set<Long>?
        ): List<CalendarEvent> = events.filter { ev ->
            val d = ev.startLocalDate()
            !d.isBefore(startDate) && !d.isAfter(endDate)
        }

        override suspend fun createEvent(
            calendarId: Long,
            title: String,
            description: String,
            location: String,
            startMillis: Long,
            endMillis: Long,
            allDay: Boolean
        ): Result<Long> {
            val id = (events.size + 1).toLong()
            events += CalendarEvent(
                id = id,
                eventId = id,
                calendarId = calendarId,
                calendarName = "Pessoal",
                accountName = "user@gmail.com",
                title = title,
                description = description,
                location = location,
                startMillis = startMillis,
                endMillis = endMillis,
                allDay = allDay,
                colorInt = 0xFF4F46E5.toInt(),
                isGoogleCalendar = true
            )
            return Result.success(id)
        }
    }

    private class FakeTaskSource : TaskDataSource {
        private val items = MutableStateFlow<List<TaskEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<TaskEntity>> = items
        override suspend fun getAll(): List<TaskEntity> = items.value
        override suspend fun getById(id: Long): TaskEntity? = items.value.firstOrNull { it.id == id }
        override suspend fun getBetweenDates(startDate: LocalDate, endDate: LocalDate): List<TaskEntity> =
            items.value.filter {
                val d = it.dueDateOrNull() ?: return@filter false
                !d.isBefore(startDate) && !d.isAfter(endDate)
            }
        override suspend fun getForDate(date: LocalDate): List<TaskEntity> =
            items.value.filter { it.dueDateOrNull() == date }

        override suspend fun create(task: TaskEntity): Long {
            val id = nextId++
            items.value = items.value + task.copy(id = id)
            return id
        }

        override suspend fun update(task: TaskEntity): Boolean {
            val idx = items.value.indexOfFirst { it.id == task.id }
            if (idx == -1) return false
            items.value = items.value.toMutableList().apply { set(idx, task) }
            return true
        }

        override suspend fun setCompleted(id: Long, completed: Boolean): Boolean {
            val existing = getById(id) ?: return false
            return update(existing.copy(isCompleted = completed))
        }

        override suspend fun deleteById(id: Long): Boolean {
            val before = items.value.size
            items.value = items.value.filterNot { it.id == id }
            return items.value.size < before
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun initialize_and_toolsList_followMcpSpec() = runTest {
        val handler = McpProtocolHandler(FakeCalendarSource(), FakeTaskSource())

        val initResult = handler.handlePayload(
            """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"test","version":"1.0"}}}"""
        )
        assertFalse(initResult.isError)
        val initJson = json.parseToJsonElement(initResult.responseJson!!).jsonObject
        assertEquals("2025-03-26", initJson["result"]!!.jsonObject["protocolVersion"]!!.jsonPrimitive.content)

        val notification = handler.handlePayload("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")
        assertNull(notification.responseJson)

        val listResult = handler.handlePayload("""{"jsonrpc":"2.0","id":2,"method":"tools/list"}""")
        val tools = json.parseToJsonElement(listResult.responseJson!!)
            .jsonObject["result"]!!.jsonObject["tools"]!!.jsonArray
        assertEquals(10, tools.size)
    }

    @Test
    fun taskLifecycle_createCompleteUpdateDelete() = runTest {
        val taskSource = FakeTaskSource()
        val handler = McpProtocolHandler(FakeCalendarSource(), taskSource)

        val created = handler.handlePayload(
            """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"create_task","arguments":{"title":"Revisar sprint","priority":"HIGH","category":"Trabalho","due_date":"2026-12-26","due_time":"10:30"}}}"""
        )
        assertFalse(created.isError)
        val createdObj = json.parseToJsonElement(created.responseJson!!).jsonObject["result"]!!
            .jsonObject["structuredContent"]!!.jsonObject["task"]!!.jsonObject
        val id = createdObj["id"]!!.jsonPrimitive.int

        val completed = handler.handlePayload(
            """{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"complete_task","arguments":{"id":$id,"completed":true}}}"""
        )
        assertFalse(completed.isError)
        assertTrue(taskSource.getById(id.toLong())!!.isCompleted)

        val deleted = handler.handlePayload(
            """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"delete_task","arguments":{"id":$id}}}"""
        )
        assertFalse(deleted.isError)
        assertNull(taskSource.getById(id.toLong()))
    }

    @Test
    fun weekAgenda_returnsBothEventsAndTasks() = runTest {
        val calSource = FakeCalendarSource()
        val taskSource = FakeTaskSource()
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        calSource.events += CalendarEvent(
            id = 10,
            eventId = 10,
            calendarId = 1,
            calendarName = "Pessoal",
            accountName = "user@gmail.com",
            title = "Reunião de alinhamento",
            description = "",
            location = "Meet",
            startMillis = today.atTime(14, 0).atZone(zone).toInstant().toEpochMilli(),
            endMillis = today.atTime(15, 0).atZone(zone).toInstant().toEpochMilli(),
            allDay = false,
            colorInt = 0xFF4F46E5.toInt(),
            isGoogleCalendar = true
        )
        taskSource.create(
            TaskEntity(
                title = "Enviar relatório",
                dueDateIso = today.toString(),
                priority = TaskPriority.URGENT,
                category = "Trabalho"
            )
        )

        val handler = McpProtocolHandler(calSource, taskSource)
        val res = handler.handlePayload(
            """{"jsonrpc":"2.0","id":9,"method":"tools/call","params":{"name":"get_week_agenda","arguments":{"week_offset":0}}}"""
        )
        assertFalse(res.isError)
        val content = json.parseToJsonElement(res.responseJson!!)
            .jsonObject["result"]!!.jsonObject["structuredContent"]!!.jsonObject
        assertEquals(1, content["events_count"]!!.jsonPrimitive.int)
        assertEquals(1, content["tasks_count"]!!.jsonPrimitive.int)
        assertTrue(content["calendar_permission_granted"]!!.jsonPrimitive.boolean)
    }
}
