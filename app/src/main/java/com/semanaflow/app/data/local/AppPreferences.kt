package com.semanaflow.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "semanaflow_prefs")

data class McpSettings(
    val port: Int = 8765,
    val allowLan: Boolean = false,
    val token: String = "",
    val autoStart: Boolean = false
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val SELECTED_CALENDAR_IDS = stringSetPreferencesKey("selected_calendar_ids")
        val CALENDAR_FILTER_INITIALIZED = booleanPreferencesKey("calendar_filter_initialized")
        val SAMPLE_TASKS_SEEDED = booleanPreferencesKey("sample_tasks_seeded")
        val MCP_PORT = intPreferencesKey("mcp_port")
        val MCP_ALLOW_LAN = booleanPreferencesKey("mcp_allow_lan")
        val MCP_TOKEN = stringPreferencesKey("mcp_token")
        val MCP_AUTO_START = booleanPreferencesKey("mcp_auto_start")
        val WEEKLY_VIEW_MODE = stringPreferencesKey("weekly_view_mode") // "agenda" | "grid"
    }

    val selectedCalendarIds: Flow<Set<Long>?> = context.dataStore.data.map { prefs ->
        if (prefs[Keys.CALENDAR_FILTER_INITIALIZED] != true) {
            null
        } else {
            prefs[Keys.SELECTED_CALENDAR_IDS]?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
        }
    }

    val weeklyViewMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.WEEKLY_VIEW_MODE] ?: "agenda"
    }

    val mcpSettings: Flow<McpSettings> = context.dataStore.data.map { prefs ->
        McpSettings(
            port = prefs[Keys.MCP_PORT] ?: 8765,
            allowLan = prefs[Keys.MCP_ALLOW_LAN] ?: false,
            token = prefs[Keys.MCP_TOKEN] ?: "",
            autoStart = prefs[Keys.MCP_AUTO_START] ?: false
        )
    }

    suspend fun getOrCreateMcpSettings(): McpSettings {
        var current = mcpSettings.first()
        if (current.token.isBlank()) {
            val generated = generateToken()
            context.dataStore.edit { prefs ->
                prefs[Keys.MCP_TOKEN] = generated
            }
            current = current.copy(token = generated)
        }
        return current
    }

    suspend fun updateMcpPort(port: Int) {
        val safePort = port.coerceIn(1024, 65535)
        context.dataStore.edit { it[Keys.MCP_PORT] = safePort }
    }

    suspend fun updateMcpAllowLan(allowLan: Boolean) {
        context.dataStore.edit { it[Keys.MCP_ALLOW_LAN] = allowLan }
    }

    suspend fun updateMcpAutoStart(autoStart: Boolean) {
        context.dataStore.edit { it[Keys.MCP_AUTO_START] = autoStart }
    }

    suspend fun regenerateMcpToken(): String {
        val token = generateToken()
        context.dataStore.edit { it[Keys.MCP_TOKEN] = token }
        return token
    }

    suspend fun setSelectedCalendarIds(ids: Set<Long>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CALENDAR_FILTER_INITIALIZED] = true
            prefs[Keys.SELECTED_CALENDAR_IDS] = ids.map { it.toString() }.toSet()
        }
    }

    suspend fun setWeeklyViewMode(mode: String) {
        context.dataStore.edit { it[Keys.WEEKLY_VIEW_MODE] = mode }
    }

    suspend fun isSampleTasksSeeded(): Boolean {
        return context.dataStore.data.first()[Keys.SAMPLE_TASKS_SEEDED] == true
    }

    suspend fun markSampleTasksSeeded() {
        context.dataStore.edit { it[Keys.SAMPLE_TASKS_SEEDED] = true }
    }

    companion object {
        fun generateToken(): String {
            val random = SecureRandom()
            val bytes = ByteArray(24)
            random.nextBytes(bytes)
            val hex = bytes.joinToString("") { "%02x".format(it) }
            return "sf_$hex"
        }
    }
}
