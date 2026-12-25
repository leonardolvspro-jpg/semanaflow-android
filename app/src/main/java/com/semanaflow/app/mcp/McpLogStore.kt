package com.semanaflow.app.mcp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

object McpLogStore {
    private const val MAX_LOGS = 40
    private val nextId = AtomicLong(1)

    private val _status = MutableStateFlow(McpServerStatus())
    val status: StateFlow<McpServerStatus> = _status.asStateFlow()

    private val _logs = MutableStateFlow<List<McpLogEntry>>(emptyList())
    val logs: StateFlow<List<McpLogEntry>> = _logs.asStateFlow()

    fun updateStatus(transform: (McpServerStatus) -> McpServerStatus) {
        _status.update(transform)
    }

    fun recordRequest(
        method: String,
        detail: String,
        httpStatus: Int,
        durationMs: Long,
        isError: Boolean = false
    ) {
        val entry = McpLogEntry(
            id = nextId.getAndIncrement(),
            timestampMillis = System.currentTimeMillis(),
            method = method,
            detail = detail,
            httpStatus = httpStatus,
            durationMs = durationMs,
            isError = isError
        )
        _logs.update { current ->
            (listOf(entry) + current).take(MAX_LOGS)
        }
        _status.update { it.copy(totalRequests = it.totalRequests + 1) }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}
