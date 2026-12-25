package com.semanaflow.app.mcp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.semanaflow.app.MainActivity
import com.semanaflow.app.R
import com.semanaflow.app.SemanaFlowApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface

class McpServerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var server: McpHttpServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServer()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                startForegroundWithNotification("Iniciando servidor MCP...")
                startServer()
            }
        }
        return START_STICKY
    }

    private fun startServer() {
        serviceScope.launch {
            val app = application as SemanaFlowApp
            val settings = app.preferences.getOrCreateMcpSettings()
            val host = if (settings.allowLan) "0.0.0.0" else "127.0.0.1"
            val displayIp = if (settings.allowLan) getLocalIpv4Address() ?: "127.0.0.1" else "127.0.0.1"

            server?.stop()
            val handler = McpProtocolHandler(
                calendarSource = app.calendarRepository,
                taskSource = app.taskRepository,
                allowedCalendarIdsProvider = { app.preferences.selectedCalendarIds.first() }
            )
            val newServer = McpHttpServer(
                host = host,
                port = settings.port,
                bearerToken = settings.token,
                protocolHandler = handler,
                onLog = { method, detail, status, duration, isError ->
                    McpLogStore.recordRequest(method, detail, status, duration, isError)
                }
            )

            runCatching {
                newServer.start()
                server = newServer
                McpLogStore.updateStatus {
                    it.copy(
                        isRunning = true,
                        host = host,
                        port = settings.port,
                        allowLan = settings.allowLan,
                        displayIp = displayIp,
                        startedAtMillis = System.currentTimeMillis(),
                        lastError = null
                    )
                }
                updateNotification("Ativo em http://$displayIp:${settings.port}/mcp")
            }.onFailure { ex ->
                McpLogStore.updateStatus {
                    it.copy(
                        isRunning = false,
                        lastError = ex.message ?: "Não foi possível abrir a porta ${settings.port}"
                    )
                }
                stopSelf()
            }
        }
    }

    private fun stopServer() {
        server?.stop()
        server = null
        McpLogStore.updateStatus {
            it.copy(
                isRunning = false,
                startedAtMillis = null
            )
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.mcp_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.mcp_channel_description)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_START_TAB, MainActivity.TAB_MCP)
        }
        val openPending = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, McpServerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SemanaFlow MCP ativo")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, "Parar", stopPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun startForegroundWithNotification(text: String) {
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    override fun onDestroy() {
        stopServer()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "semanaflow_mcp_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.semanaflow.app.mcp.START"
        const val ACTION_STOP = "com.semanaflow.app.mcp.STOP"

        fun start(context: Context) {
            val intent = Intent(context, McpServerService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, McpServerService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun getLocalIpv4Address(): String? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                for (iface in interfaces) {
                    if (!iface.isUp || iface.isLoopback) continue
                    for (addr in iface.inetAddresses) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            return addr.hostAddress
                        }
                    }
                }
                null
            }.getOrNull()
        }
    }
}
