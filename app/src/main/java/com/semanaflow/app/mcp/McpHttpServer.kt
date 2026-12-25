package com.semanaflow.app.mcp

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

class McpHttpServer(
    private val host: String,
    private val port: Int,
    private val bearerToken: String,
    private val protocolHandler: McpProtocolHandler,
    private val onLog: (method: String, detail: String, status: Int, durationMs: Long, isError: Boolean) -> Unit = { _, _, _, _, _ -> }
) {
    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    fun start() {
        if (isRunning) return
        val bindAddress = InetAddress.getByName(host)
        val socket = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(bindAddress, port))
        }
        serverSocket = socket
        isRunning = true

        val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = serverScope
        acceptJob = serverScope.launch {
            while (isActive && !socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: SocketException) {
                    break
                } catch (_: Exception) {
                    continue
                }
                launch {
                    handleClient(client)
                }
            }
        }
    }

    fun stop() {
        isRunning = false
        acceptJob?.cancel()
        runCatching { serverSocket?.close() }
        serverSocket = null
        scope?.cancel()
        scope = null
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 15_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()
            val startNanos = System.nanoTime()

            val request = readHttpRequest(input) ?: return
            val path = request.path.substringBefore('?')

            // CORS preflight
            if (request.method.equals("OPTIONS", ignoreCase = true)) {
                writeResponse(output, 204, "No Content", "text/plain", ByteArray(0))
                return
            }

            // Health check (unauthenticated)
            if (request.method.equals("GET", ignoreCase = true) && path == "/health") {
                val body = """{"status":"ok","service":"semanaflow-mcp","protocol":"${McpProtocolHandler.LATEST_PROTOCOL_VERSION}","tools":${McpToolCatalog.tools.size}}"""
                writeResponse(output, 200, "OK", "application/json", body.toByteArray(StandardCharsets.UTF_8))
                return
            }

            // Endpoint path validation
            if (path != "/mcp" && path != "/") {
                val body = """{"error":"Not Found","hint":"Use POST /mcp com Authorization: Bearer <token>"}"""
                writeResponse(output, 404, "Not Found", "application/json", body.toByteArray(StandardCharsets.UTF_8))
                val duration = (System.nanoTime() - startNanos) / 1_000_000
                onLog("${request.method} $path", "Rota não encontrada", 404, duration, true)
                return
            }

            // Authorization check for MCP endpoint
            if (!isAuthorized(request.headers)) {
                val body = """{"jsonrpc":"2.0","id":null,"error":{"code":-32001,"message":"Não autorizado. Envie Authorization: Bearer <token>."}}"""
                writeResponse(output, 401, "Unauthorized", "application/json", body.toByteArray(StandardCharsets.UTF_8))
                val duration = (System.nanoTime() - startNanos) / 1_000_000
                onLog("${request.method} $path", "Token inválido ou ausente", 401, duration, true)
                return
            }

            if (request.method.equals("GET", ignoreCase = true)) {
                val body = """{"error":"Method Not Allowed","hint":"Envie requisições MCP via POST /mcp (JSON-RPC 2.0 Streamable HTTP)."}"""
                writeResponse(output, 405, "Method Not Allowed", "application/json", body.toByteArray(StandardCharsets.UTF_8))
                return
            }

            if (!request.method.equals("POST", ignoreCase = true)) {
                val body = """{"error":"Method Not Allowed"}"""
                writeResponse(output, 405, "Method Not Allowed", "application/json", body.toByteArray(StandardCharsets.UTF_8))
                return
            }

            val dispatch = protocolHandler.handlePayload(request.body)
            val duration = (System.nanoTime() - startNanos) / 1_000_000
            if (dispatch.responseJson == null) {
                writeResponse(output, 202, "Accepted", "text/plain", ByteArray(0))
                onLog(dispatch.methodName, dispatch.detail, 202, duration, dispatch.isError)
            } else {
                writeResponse(
                    output,
                    200,
                    "OK",
                    "application/json",
                    dispatch.responseJson.toByteArray(StandardCharsets.UTF_8)
                )
                onLog(dispatch.methodName, dispatch.detail, 200, duration, dispatch.isError)
            }
        }
    }

    private fun isAuthorized(headers: Map<String, String>): Boolean {
        val provided = headers["authorization"]?.let { value ->
            if (value.startsWith("Bearer ", ignoreCase = true)) {
                value.substring(7).trim()
            } else {
                value.trim()
            }
        } ?: headers["x-mcp-token"]?.trim() ?: return false

        val expectedBytes = bearerToken.toByteArray(StandardCharsets.UTF_8)
        val providedBytes = provided.toByteArray(StandardCharsets.UTF_8)
        return expectedBytes.isNotEmpty() && MessageDigest.isEqual(expectedBytes, providedBytes)
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String
    )

    private fun readHttpRequest(input: BufferedInputStream): HttpRequest? {
        val requestLine = readLineAscii(input) ?: return null
        if (requestLine.isBlank()) return null
        val parts = requestLine.split(" ")
        if (parts.size < 2) return null
        val method = parts[0]
        val path = parts[1]

        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = readLineAscii(input) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase()] =
                    line.substring(colon + 1).trim()
            }
        }

        val transferEncoding = headers["transfer-encoding"].orEmpty()
        val bodyBytes = if (transferEncoding.contains("chunked", ignoreCase = true)) {
            readChunkedBody(input)
        } else {
            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
            if (contentLength > 0) readExact(input, contentLength) else ByteArray(0)
        }

        return HttpRequest(
            method = method,
            path = path,
            headers = headers,
            body = String(bodyBytes, StandardCharsets.UTF_8)
        )
    }

    private fun readLineAscii(input: BufferedInputStream): String? {
        val buffer = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (buffer.size() == 0) null else buffer.toString(StandardCharsets.ISO_8859_1.name())
            }
            if (b == '\n'.code) {
                val raw = buffer.toByteArray()
                val len = if (prev == '\r'.code && raw.isNotEmpty()) raw.size - 1 else raw.size
                return String(raw, 0, len, StandardCharsets.ISO_8859_1)
            }
            buffer.write(b)
            prev = b
            if (buffer.size() > 16_384) return null
        }
    }

    private fun readExact(input: BufferedInputStream, length: Int): ByteArray {
        val out = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(out, offset, length - offset)
            if (read == -1) break
            offset += read
        }
        return if (offset == length) out else out.copyOf(offset)
    }

    private fun readChunkedBody(input: BufferedInputStream): ByteArray {
        val output = ByteArrayOutputStream()
        while (output.size() < MAX_BODY_BYTES) {
            val sizeLine = readLineAscii(input)?.substringBefore(';')?.trim() ?: break
            val size = sizeLine.toIntOrNull(16) ?: break
            if (size == 0) {
                readLineAscii(input)
                break
            }
            val chunk = readExact(input, size)
            output.write(chunk)
            readLineAscii(input) // trailing CRLF
        }
        return output.toByteArray()
    }

    private fun writeResponse(
        output: OutputStream,
        statusCode: Int,
        reason: String,
        contentType: String,
        body: ByteArray
    ) {
        val headers = buildString {
            append("HTTP/1.1 $statusCode $reason\r\n")
            append("Content-Type: $contentType; charset=utf-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Headers: Authorization, Content-Type, X-MCP-Token, Mcp-Session-Id\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.ISO_8859_1))
        if (body.isNotEmpty()) {
            output.write(body)
        }
        output.flush()
    }

    companion object {
        private const val MAX_BODY_BYTES = 1_048_576 // 1 MB
    }
}
