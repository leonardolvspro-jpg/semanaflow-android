package com.semanaflow.app

import com.semanaflow.app.data.calendar.CalendarDataSource
import com.semanaflow.app.data.model.CalendarEvent
import com.semanaflow.app.data.model.DeviceCalendar
import com.semanaflow.app.data.model.TaskEntity
import com.semanaflow.app.data.repository.TaskDataSource
import com.semanaflow.app.mcp.McpHttpServer
import com.semanaflow.app.mcp.McpProtocolHandler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.time.LocalDate

class McpHttpServerTest {

    private fun pickFreePort(): Int = ServerSocket(0).use { it.localPort }

    private val emptyCalendar = object : CalendarDataSource {
        override fun hasReadPermission(): Boolean = true
        override fun hasWritePermission(): Boolean = false
        override suspend fun getCalendars(): List<DeviceCalendar> = emptyList()
        override suspend fun getEvents(
            startDate: LocalDate,
            endDate: LocalDate,
            allowedCalendarIds: Set<Long>?
        ): List<CalendarEvent> = emptyList()
        override suspend fun createEvent(
            calendarId: Long,
            title: String,
            description: String,
            location: String,
            startMillis: Long,
            endMillis: Long,
            allDay: Boolean
        ): Result<Long> = Result.failure(UnsupportedOperationException())
    }

    private val emptyTasks = object : TaskDataSource {
        override fun observeAll(): Flow<List<TaskEntity>> = flowOf(emptyList())
        override suspend fun getAll(): List<TaskEntity> = emptyList()
        override suspend fun getById(id: Long): TaskEntity? = null
        override suspend fun getBetweenDates(startDate: LocalDate, endDate: LocalDate): List<TaskEntity> = emptyList()
        override suspend fun getForDate(date: LocalDate): List<TaskEntity> = emptyList()
        override suspend fun create(task: TaskEntity): Long = 1L
        override suspend fun update(task: TaskEntity): Boolean = false
        override suspend fun setCompleted(id: Long, completed: Boolean): Boolean = false
        override suspend fun deleteById(id: Long): Boolean = false
    }

    @Test
    fun httpServer_enforcesBearerAuthAndServesHealthAndMcp() {
        val port = pickFreePort()
        val token = "sf_test_token_123"
        val server = McpHttpServer(
            host = "127.0.0.1",
            port = port,
            bearerToken = token,
            protocolHandler = McpProtocolHandler(emptyCalendar, emptyTasks)
        )
        server.start()
        try {
            // /health works without auth
            val healthConn = URL("http://127.0.0.1:$port/health").openConnection() as HttpURLConnection
            assertEquals(200, healthConn.responseCode)
            val healthBody = healthConn.inputStream.bufferedReader().readText()
            assertTrue(healthBody.contains("semanaflow-mcp"))
            healthConn.disconnect()

            // /mcp rejects missing token
            val unauthConn = (URL("http://127.0.0.1:$port/mcp").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            unauthConn.outputStream.use {
                it.write("""{"jsonrpc":"2.0","id":1,"method":"ping"}""".toByteArray(StandardCharsets.UTF_8))
            }
            assertEquals(401, unauthConn.responseCode)
            unauthConn.disconnect()

            // /mcp accepts valid Bearer token
            val authConn = (URL("http://127.0.0.1:$port/mcp").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
            }
            authConn.outputStream.use {
                it.write("""{"jsonrpc":"2.0","id":7,"method":"tools/list"}""".toByteArray(StandardCharsets.UTF_8))
            }
            assertEquals(200, authConn.responseCode)
            val responseBody = authConn.inputStream.bufferedReader(StandardCharsets.UTF_8).readText()
            assertTrue(responseBody.contains("get_week_agenda"))
            assertTrue(responseBody.contains("create_task"))
            authConn.disconnect()
        } finally {
            server.stop()
        }
    }
}
