package com.semanaflow.app.ui.mcp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.semanaflow.app.SemanaFlowApp
import com.semanaflow.app.data.local.McpSettings
import com.semanaflow.app.mcp.McpLogEntry
import com.semanaflow.app.mcp.McpLogStore
import com.semanaflow.app.mcp.McpServerService
import com.semanaflow.app.mcp.McpServerStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

data class McpUiState(
    val settings: McpSettings = McpSettings(),
    val status: McpServerStatus = McpServerStatus(),
    val logs: List<McpLogEntry> = emptyList(),
    val selfTestResult: String? = null,
    val isTesting: Boolean = false,
    val localIp: String = "127.0.0.1"
) {
    val activeEndpointUrl: String
        get() = if (status.isRunning) status.endpointUrl
        else "http://${if (settings.allowLan) localIp else "127.0.0.1"}:${settings.port}/mcp"

    val mcpConfigJson: String
        get() = """
            {
              "mcpServers": {
                "semanaflow": {
                  "url": "$activeEndpointUrl",
                  "headers": {
                    "Authorization": "Bearer ${settings.token}"
                  }
                }
              }
            }
        """.trimIndent()

    val curlCommand: String
        get() = """curl -X POST "$activeEndpointUrl" -H "Content-Type: application/json" -H "Authorization: Bearer ${settings.token}" -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}'"""
}

class McpViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SemanaFlowApp
    private val prefs = app.preferences

    private val _selfTestResult = MutableStateFlow<String?>(null)
    private val _isTesting = MutableStateFlow(false)
    private val _localIp = MutableStateFlow(McpServerService.getLocalIpv4Address() ?: "127.0.0.1")

    val uiState: StateFlow<McpUiState> = combine(
        prefs.mcpSettings,
        McpLogStore.status,
        McpLogStore.logs,
        _selfTestResult,
        _isTesting,
        _localIp
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val logs = values[2] as List<McpLogEntry>
        McpUiState(
            settings = values[0] as McpSettings,
            status = values[1] as McpServerStatus,
            logs = logs,
            selfTestResult = values[3] as String?,
            isTesting = values[4] as Boolean,
            localIp = values[5] as String
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = McpUiState()
    )

    init {
        viewModelScope.launch {
            prefs.getOrCreateMcpSettings()
            _localIp.value = McpServerService.getLocalIpv4Address() ?: "127.0.0.1"
        }
    }

    fun toggleServer() {
        _localIp.value = McpServerService.getLocalIpv4Address() ?: "127.0.0.1"
        if (McpLogStore.status.value.isRunning) {
            McpServerService.stop(app)
        } else {
            McpServerService.start(app)
        }
    }

    fun updatePort(portText: String) {
        val port = portText.toIntOrNull() ?: return
        if (port !in 1024..65535) return
        viewModelScope.launch {
            prefs.updateMcpPort(port)
            if (McpLogStore.status.value.isRunning) {
                McpServerService.start(app)
            }
        }
    }

    fun setAllowLan(allow: Boolean) {
        viewModelScope.launch {
            prefs.updateMcpAllowLan(allow)
            _localIp.value = McpServerService.getLocalIpv4Address() ?: "127.0.0.1"
            if (McpLogStore.status.value.isRunning) {
                McpServerService.start(app)
            }
        }
    }

    fun regenerateToken() {
        viewModelScope.launch {
            prefs.regenerateMcpToken()
            if (McpLogStore.status.value.isRunning) {
                McpServerService.start(app)
            }
        }
    }

    fun clearLogs() {
        McpLogStore.clearLogs()
    }

    fun runSelfTest() {
        val status = McpLogStore.status.value
        val settings = uiState.value.settings
        if (!status.isRunning) {
            _selfTestResult.value = "Inicie o servidor MCP antes de executar o autoteste."
            return
        }
        viewModelScope.launch {
            _isTesting.value = true
            _selfTestResult.value = null
            val message = withContext(Dispatchers.IO) {
                runCatching {
                    val url = URL("http://127.0.0.1:${status.port}/mcp")
                    val initResp = postJson(
                        url,
                        settings.token,
                        """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"semanaflow-selftest","version":"1.0"}}}"""
                    )
                    val toolsResp = postJson(
                        url,
                        settings.token,
                        """{"jsonrpc":"2.0","id":2,"method":"tools/list"}"""
                    )
                    val tasksResp = postJson(
                        url,
                        settings.token,
                        """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"list_tasks","arguments":{"status":"pending"}}}"""
                    )
                    "OK · initialize(${initResp.first}), tools/list(${toolsResp.first}), list_tasks(${tasksResp.first})"
                }.getOrElse { ex ->
                    "Falha no autoteste: ${ex.message}"
                }
            }
            _selfTestResult.value = message
            _isTesting.value = false
        }
    }

    private fun postJson(url: URL, token: String, body: String): Pair<Int, String> {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5_000
            readTimeout = 5_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
        }
        return try {
            conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } finally {
            conn.disconnect()
        }
    }
}
