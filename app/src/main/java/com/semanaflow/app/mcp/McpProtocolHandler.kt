package com.semanaflow.app.mcp

import com.semanaflow.app.data.calendar.CalendarDataSource
import com.semanaflow.app.data.model.CalendarEvent
import com.semanaflow.app.data.model.TaskCategory
import com.semanaflow.app.data.model.TaskEntity
import com.semanaflow.app.data.model.TaskPriority
import com.semanaflow.app.data.repository.TaskDataSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

data class McpDispatchResult(
    val responseJson: String?, // null for JSON-RPC notifications
    val methodName: String,
    val detail: String,
    val isError: Boolean = false
)

class McpProtocolHandler(
    private val calendarSource: CalendarDataSource,
    private val taskSource: TaskDataSource,
    private val allowedCalendarIdsProvider: suspend () -> Set<Long>? = { null }
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val isoDateTimeFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    suspend fun handlePayload(rawBody: String): McpDispatchResult {
        val parsed = runCatching { json.parseToJsonElement(rawBody) }.getOrElse { ex ->
            return McpDispatchResult(
                responseJson = jsonRpcError(JsonNull, -32700, "JSON inválido: ${ex.message}"),
                methodName = "parse_error",
                detail = ex.message ?: "Erro ao interpretar JSON",
                isError = true
            )
        }

        if (parsed !is JsonObject) {
            return McpDispatchResult(
                responseJson = jsonRpcError(JsonNull, -32600, "Requisição JSON-RPC deve ser um objeto."),
                methodName = "invalid_request",
                detail = "Payload não é um objeto JSON",
                isError = true
            )
        }

        val id = parsed["id"]
        val method = parsed["method"]?.jsonPrimitive?.contentOrNull
        val params = parsed["params"] as? JsonObject

        if (method.isNullOrBlank()) {
            return McpDispatchResult(
                responseJson = jsonRpcError(id ?: JsonNull, -32600, "Campo 'method' obrigatório."),
                methodName = "invalid_request",
                detail = "Método ausente",
                isError = true
            )
        }

        // JSON-RPC notifications have no "id"
        if (id == null) {
            return McpDispatchResult(
                responseJson = null,
                methodName = method,
                detail = "Notificação recebida"
            )
        }

        return try {
            when (method) {
                "initialize" -> {
                    val requestedVersion = params?.get("protocolVersion")?.jsonPrimitive?.contentOrNull
                    val protocolVersion = requestedVersion?.takeIf { it in SUPPORTED_PROTOCOLS }
                        ?: LATEST_PROTOCOL_VERSION
                    val result = buildJsonObject {
                        put("protocolVersion", protocolVersion)
                        put("capabilities", buildJsonObject {
                            put("tools", buildJsonObject { put("listChanged", false) })
                            put("resources", buildJsonObject { put("listChanged", false) })
                        })
                        put("serverInfo", buildJsonObject {
                            put("name", "semanaflow-android")
                            put("version", "1.0.0")
                        })
                        put("instructions", "Servidor MCP do app SemanaFlow (Android). Use as ferramentas para consultar eventos do Google Agenda, gerenciar tarefas locais e sincronizar o widget da tela inicial.")
                    }
                    McpDispatchResult(jsonRpcResult(id, result), method, "Handshake v$protocolVersion")
                }

                "ping" -> {
                    McpDispatchResult(jsonRpcResult(id, buildJsonObject {}), method, "pong")
                }

                "tools/list" -> {
                    val result = buildJsonObject {
                        put("tools", buildToolDefinitions())
                    }
                    McpDispatchResult(jsonRpcResult(id, result), method, "${McpToolCatalog.tools.size} ferramentas")
                }

                "tools/call" -> {
                    val toolName = params?.get("name")?.jsonPrimitive?.contentOrNull
                        ?: return McpDispatchResult(
                            jsonRpcError(id, -32602, "Parâmetro 'name' obrigatório em tools/call."),
                            method,
                            "Nome de ferramenta ausente",
                            isError = true
                        )
                    val args = params["arguments"] as? JsonObject ?: buildJsonObject {}
                    val toolOutput = executeTool(toolName, args)
                    McpDispatchResult(
                        responseJson = jsonRpcResult(id, toolOutput.first),
                        methodName = "tool:$toolName",
                        detail = toolOutput.second,
                        isError = toolOutput.third
                    )
                }

                "resources/list" -> {
                    val result = buildJsonObject {
                        put("resources", buildJsonArray {
                            add(buildJsonObject {
                                put("uri", "semanaflow://week/current")
                                put("name", "Agenda da Semana Atual")
                                put("description", "Eventos do Google Agenda e tarefas locais da semana corrente.")
                                put("mimeType", "application/json")
                            })
                            add(buildJsonObject {
                                put("uri", "semanaflow://tasks/today")
                                put("name", "Tarefas de Hoje")
                                put("description", "Tarefas agendadas para hoje.")
                                put("mimeType", "application/json")
                            })
                            add(buildJsonObject {
                                put("uri", "semanaflow://tasks/pending")
                                put("name", "Tarefas Pendentes")
                                put("description", "Todas as tarefas ainda não concluídas.")
                                put("mimeType", "application/json")
                            })
                        })
                    }
                    McpDispatchResult(jsonRpcResult(id, result), method, "3 recursos")
                }

                "resources/read" -> {
                    val uri = params?.get("uri")?.jsonPrimitive?.contentOrNull
                        ?: return McpDispatchResult(
                            jsonRpcError(id, -32602, "Parâmetro 'uri' obrigatório."),
                            method,
                            "URI ausente",
                            isError = true
                        )
                    val content = readResource(uri)
                        ?: return McpDispatchResult(
                            jsonRpcError(id, -32002, "Recurso não encontrado: $uri"),
                            method,
                            uri,
                            isError = true
                        )
                    val result = buildJsonObject {
                        put("contents", buildJsonArray {
                            add(buildJsonObject {
                                put("uri", uri)
                                put("mimeType", "application/json")
                                put("text", content)
                            })
                        })
                    }
                    McpDispatchResult(jsonRpcResult(id, result), method, uri)
                }

                else -> {
                    McpDispatchResult(
                        jsonRpcError(id, -32601, "Método não suportado: $method"),
                        method,
                        "Método desconhecido",
                        isError = true
                    )
                }
            }
        } catch (ex: Exception) {
            McpDispatchResult(
                jsonRpcError(id, -32603, "Erro interno: ${ex.message}"),
                method,
                ex.message ?: "Erro interno",
                isError = true
            )
        }
    }

    private suspend fun readResource(uri: String): String? {
        return when (uri) {
            "semanaflow://week/current" -> buildWeekAgendaJson(LocalDate.now()).toString()
            "semanaflow://tasks/today" -> {
                val today = LocalDate.now()
                val tasks = taskSource.getForDate(today)
                buildJsonObject {
                    put("date", today.toString())
                    put("tasks", buildJsonArray { tasks.forEach { add(it.toJson()) } })
                }.toString()
            }
            "semanaflow://tasks/pending" -> {
                val tasks = taskSource.getAll().filter { !it.isCompleted }
                buildJsonObject {
                    put("count", tasks.size)
                    put("tasks", buildJsonArray { tasks.forEach { add(it.toJson()) } })
                }.toString()
            }
            else -> null
        }
    }

    private suspend fun executeTool(
        name: String,
        args: JsonObject
    ): Triple<JsonObject, String, Boolean> {
        return when (name) {
            "list_calendars" -> {
                if (!calendarSource.hasReadPermission()) {
                    return toolError("Permissão READ_CALENDAR ainda não foi concedida no app SemanaFlow.")
                }
                val calendars = calendarSource.getCalendars()
                val payload = buildJsonObject {
                    put("count", calendars.size)
                    put("calendars", buildJsonArray {
                        calendars.forEach { cal ->
                            add(buildJsonObject {
                                put("id", cal.id)
                                put("name", cal.displayName)
                                put("account_name", cal.accountName)
                                put("account_type", cal.accountType)
                                put("is_google", cal.isGoogleAccount)
                                put("is_primary", cal.isPrimary)
                                put("is_visible", cal.isVisible)
                                put("can_write", cal.canWrite)
                            })
                        }
                    })
                }
                toolOk(payload, "${calendars.size} agendas")
            }

            "get_events" -> {
                if (!calendarSource.hasReadPermission()) {
                    return toolError("Permissão READ_CALENDAR ainda não foi concedida no app SemanaFlow.")
                }
                val startStr = args.str("start_date") ?: LocalDate.now().toString()
                val endStr = args.str("end_date") ?: startStr
                val startDate = runCatching { LocalDate.parse(startStr) }.getOrNull()
                    ?: return toolError("start_date inválido. Use YYYY-MM-DD.")
                val endDate = runCatching { LocalDate.parse(endStr) }.getOrNull()
                    ?: return toolError("end_date inválido. Use YYYY-MM-DD.")
                if (endDate.isBefore(startDate)) {
                    return toolError("end_date não pode ser anterior a start_date.")
                }
                val calendarId = args.long("calendar_id")
                val filterIds = if (calendarId != null) setOf(calendarId) else allowedCalendarIdsProvider()
                val events = calendarSource.getEvents(startDate, endDate, filterIds)
                val payload = buildJsonObject {
                    put("start_date", startDate.toString())
                    put("end_date", endDate.toString())
                    put("count", events.size)
                    put("events", buildJsonArray { events.forEach { add(it.toJson()) } })
                }
                toolOk(payload, "${events.size} eventos ($startDate..$endDate)")
            }

            "get_week_agenda" -> {
                val refDate = args.str("reference_date")?.let {
                    runCatching { LocalDate.parse(it) }.getOrNull()
                } ?: LocalDate.now()
                val weekOffset = args.int("week_offset") ?: 0
                val payload = buildWeekAgendaJson(refDate.plusWeeks(weekOffset.toLong()))
                val start = payload["week_start"]?.jsonPrimitive?.contentOrNull.orEmpty()
                toolOk(payload, "Semana de $start")
            }

            "create_event" -> {
                if (!calendarSource.hasWritePermission()) {
                    return toolError("Permissão WRITE_CALENDAR não concedida no app SemanaFlow.")
                }
                val title = args.str("title")?.takeIf { it.isNotBlank() }
                    ?: return toolError("Campo 'title' é obrigatório.")
                val dateStr = args.str("date")
                    ?: return toolError("Campo 'date' (YYYY-MM-DD) é obrigatório.")
                val date = runCatching { LocalDate.parse(dateStr) }.getOrNull()
                    ?: return toolError("Formato de data inválido. Use YYYY-MM-DD.")
                val allDay = args.bool("all_day") ?: false
                val startTimeStr = args.str("start_time") ?: "09:00"
                val endTimeStr = args.str("end_time") ?: "10:00"
                val description = args.str("description").orEmpty()
                val location = args.str("location").orEmpty()

                val calendars = calendarSource.getCalendars().filter { it.canWrite }
                val targetCalendarId = args.long("calendar_id")
                    ?: calendars.firstOrNull { it.isGoogleAccount && it.isPrimary }?.id
                    ?: calendars.firstOrNull { it.isGoogleAccount }?.id
                    ?: calendars.firstOrNull()?.id
                    ?: return toolError("Nenhuma agenda com permissão de escrita encontrada.")

                val (startMillis, endMillis) = if (allDay) {
                    val utc = ZoneId.of("UTC")
                    val start = date.atStartOfDay(utc).toInstant().toEpochMilli()
                    val end = date.plusDays(1).atStartOfDay(utc).toInstant().toEpochMilli()
                    start to end
                } else {
                    val zone = ZoneId.systemDefault()
                    val startTime = runCatching { LocalTime.parse(startTimeStr, timeFormatter) }.getOrNull()
                        ?: return toolError("start_time inválido. Use HH:mm.")
                    val endTime = runCatching { LocalTime.parse(endTimeStr, timeFormatter) }.getOrNull()
                        ?: return toolError("end_time inválido. Use HH:mm.")
                    val startDt = LocalDateTime.of(date, startTime).atZone(zone)
                    var endDt = LocalDateTime.of(date, endTime).atZone(zone)
                    if (!endDt.isAfter(startDt)) {
                        endDt = startDt.plusHours(1)
                    }
                    startDt.toInstant().toEpochMilli() to endDt.toInstant().toEpochMilli()
                }

                val created = calendarSource.createEvent(
                    calendarId = targetCalendarId,
                    title = title,
                    description = description,
                    location = location,
                    startMillis = startMillis,
                    endMillis = endMillis,
                    allDay = allDay
                )
                created.fold(
                    onSuccess = { eventId ->
                        val payload = buildJsonObject {
                            put("created", true)
                            put("event_id", eventId)
                            put("calendar_id", targetCalendarId)
                            put("title", title)
                            put("date", date.toString())
                        }
                        toolOk(payload, "Evento #$eventId criado")
                    },
                    onFailure = { ex ->
                        toolError("Falha ao criar evento: ${ex.message}")
                    }
                )
            }

            "list_tasks" -> {
                val status = args.str("status")?.lowercase() ?: "all"
                val category = args.str("category")
                val priorityStr = args.str("priority")
                val dateFilter = args.str("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val today = LocalDate.now()

                val filtered = taskSource.getAll().filter { task ->
                    val statusMatch = when (status) {
                        "pending", "open" -> !task.isCompleted
                        "completed", "done" -> task.isCompleted
                        "today" -> task.isDueToday(today)
                        "overdue" -> task.isOverdue(today)
                        else -> true
                    }
                    val catMatch = category.isNullOrBlank() || task.category.equals(category, ignoreCase = true)
                    val prioMatch = priorityStr.isNullOrBlank() ||
                        task.priority.name.equals(priorityStr, ignoreCase = true) ||
                        task.priority.label.equals(priorityStr, ignoreCase = true)
                    val dateMatch = dateFilter == null || task.dueDateOrNull() == dateFilter
                    statusMatch && catMatch && prioMatch && dateMatch
                }

                val payload = buildJsonObject {
                    put("count", filtered.size)
                    put("tasks", buildJsonArray { filtered.forEach { add(it.toJson()) } })
                }
                toolOk(payload, "${filtered.size} tarefas")
            }

            "create_task" -> {
                val title = args.str("title")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return toolError("Campo 'title' é obrigatório.")
                val dueDate = args.str("due_date")?.takeIf { it.isNotBlank() }?.let {
                    runCatching { LocalDate.parse(it).toString() }.getOrElse {
                        return toolError("due_date inválido. Use YYYY-MM-DD.")
                    }
                }
                val dueTime = args.str("due_time")?.takeIf { it.isNotBlank() }?.let {
                    runCatching { LocalTime.parse(it, timeFormatter).format(timeFormatter) }.getOrElse {
                        return toolError("due_time inválido. Use HH:mm.")
                    }
                }
                val task = TaskEntity(
                    title = title,
                    notes = args.str("notes").orEmpty().trim(),
                    dueDateIso = dueDate,
                    dueTimeIso = dueTime,
                    priority = TaskPriority.fromString(args.str("priority")),
                    category = args.str("category")?.trim().takeUnless { it.isNullOrEmpty() }
                        ?: TaskCategory.GENERAL.label
                )
                val newId = taskSource.create(task)
                val saved = task.copy(id = newId)
                toolOk(buildJsonObject {
                    put("created", true)
                    put("task", saved.toJson())
                }, "Tarefa #$newId criada")
            }

            "update_task" -> {
                val id = args.long("id") ?: return toolError("Campo 'id' é obrigatório.")
                val existing = taskSource.getById(id)
                    ?: return toolError("Tarefa #$id não encontrada.")
                val newDate = when {
                    !args.containsKey("due_date") -> existing.dueDateIso
                    args["due_date"] == JsonNull || args.str("due_date").isNullOrBlank() -> null
                    else -> runCatching { LocalDate.parse(args.str("due_date")!!).toString() }.getOrElse {
                        return toolError("due_date inválido. Use YYYY-MM-DD.")
                    }
                }
                val newTime = when {
                    !args.containsKey("due_time") -> existing.dueTimeIso
                    args["due_time"] == JsonNull || args.str("due_time").isNullOrBlank() -> null
                    else -> runCatching { LocalTime.parse(args.str("due_time")!!, timeFormatter).format(timeFormatter) }.getOrElse {
                        return toolError("due_time inválido. Use HH:mm.")
                    }
                }
                val updated = existing.copy(
                    title = args.str("title")?.trim()?.takeIf { it.isNotEmpty() } ?: existing.title,
                    notes = if (args.containsKey("notes")) args.str("notes").orEmpty().trim() else existing.notes,
                    dueDateIso = newDate,
                    dueTimeIso = newTime,
                    priority = if (args.containsKey("priority")) TaskPriority.fromString(args.str("priority")) else existing.priority,
                    category = args.str("category")?.trim()?.takeIf { it.isNotEmpty() } ?: existing.category,
                    isCompleted = args.bool("is_completed") ?: existing.isCompleted
                )
                taskSource.update(updated)
                toolOk(buildJsonObject {
                    put("updated", true)
                    put("task", updated.toJson())
                }, "Tarefa #$id atualizada")
            }

            "complete_task" -> {
                val id = args.long("id") ?: return toolError("Campo 'id' é obrigatório.")
                val completed = args.bool("completed") ?: true
                val ok = taskSource.setCompleted(id, completed)
                if (!ok) return toolError("Tarefa #$id não encontrada.")
                toolOk(buildJsonObject {
                    put("id", id)
                    put("is_completed", completed)
                }, if (completed) "Tarefa #$id concluída" else "Tarefa #$id reaberta")
            }

            "delete_task" -> {
                val id = args.long("id") ?: return toolError("Campo 'id' é obrigatório.")
                val deleted = taskSource.deleteById(id)
                if (!deleted) return toolError("Tarefa #$id não encontrada.")
                toolOk(buildJsonObject {
                    put("deleted", true)
                    put("id", id)
                }, "Tarefa #$id excluída")
            }

            "get_categories" -> {
                val tasks = taskSource.getAll()
                val grouped = tasks.groupBy { it.category }
                val labels = (TaskCategory.defaultLabels + grouped.keys).distinct()
                val payload = buildJsonObject {
                    put("categories", buildJsonArray {
                        labels.forEach { label ->
                            val list = grouped[label].orEmpty()
                            add(buildJsonObject {
                                put("name", label)
                                put("total", list.size)
                                put("pending", list.count { !it.isCompleted })
                                put("completed", list.count { it.isCompleted })
                            })
                        }
                    })
                }
                toolOk(payload, "${labels.size} categorias")
            }

            else -> toolError("Ferramenta desconhecida: $name")
        }
    }

    private suspend fun buildWeekAgendaJson(referenceDate: LocalDate): JsonObject {
        val weekStart = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)
        val hasCalendarPermission = calendarSource.hasReadPermission()
        val events = if (hasCalendarPermission) {
            calendarSource.getEvents(weekStart, weekEnd, allowedCalendarIdsProvider())
        } else {
            emptyList()
        }
        val tasks = taskSource.getBetweenDates(weekStart, weekEnd)
        val overdueTasks = taskSource.getAll().filter { it.isOverdue(LocalDate.now()) }

        return buildJsonObject {
            put("week_start", weekStart.toString())
            put("week_end", weekEnd.toString())
            put("calendar_permission_granted", hasCalendarPermission)
            put("events_count", events.size)
            put("tasks_count", tasks.size)
            put("overdue_tasks_count", overdueTasks.size)
            put("events", buildJsonArray { events.forEach { add(it.toJson()) } })
            put("tasks", buildJsonArray { tasks.forEach { add(it.toJson()) } })
            if (overdueTasks.isNotEmpty()) {
                put("overdue_tasks", buildJsonArray { overdueTasks.forEach { add(it.toJson()) } })
            }
        }
    }

    private fun buildToolDefinitions(): JsonArray = buildJsonArray {
        add(toolDef(
            name = "list_calendars",
            description = "Lista todas as agendas (Google Agenda e locais) disponíveis no dispositivo Android.",
            properties = emptyMap()
        ))
        add(toolDef(
            name = "get_events",
            description = "Busca eventos do Google Agenda no intervalo start_date..end_date (formato YYYY-MM-DD).",
            properties = mapOf(
                "start_date" to prop("string", "Data inicial (YYYY-MM-DD)"),
                "end_date" to prop("string", "Data final (YYYY-MM-DD)"),
                "calendar_id" to prop("integer", "Opcional: filtra por uma agenda específica")
            ),
            required = listOf("start_date", "end_date")
        ))
        add(toolDef(
            name = "get_week_agenda",
            description = "Retorna eventos do Google Agenda e tarefas locais de uma semana (segunda a domingo).",
            properties = mapOf(
                "reference_date" to prop("string", "Data de referência (YYYY-MM-DD). Padrão: hoje."),
                "week_offset" to prop("integer", "Deslocamento de semanas (-1 anterior, 0 atual, +1 próxima).")
            )
        ))
        add(toolDef(
            name = "create_event",
            description = "Cria um novo evento na agenda do usuário (requer permissão WRITE_CALENDAR).",
            properties = mapOf(
                "title" to prop("string", "Título do compromisso"),
                "date" to prop("string", "Data (YYYY-MM-DD)"),
                "start_time" to prop("string", "Hora inicial (HH:mm). Padrão: 09:00"),
                "end_time" to prop("string", "Hora final (HH:mm). Padrão: 10:00"),
                "all_day" to prop("boolean", "Evento de dia inteiro"),
                "description" to prop("string", "Descrição / notas"),
                "location" to prop("string", "Local"),
                "calendar_id" to prop("integer", "ID da agenda alvo (opcional)")
            ),
            required = listOf("title", "date")
        ))
        add(toolDef(
            name = "list_tasks",
            description = "Lista tarefas locais do SemanaFlow com filtros opcionais.",
            properties = mapOf(
                "status" to prop("string", "all, pending, completed, today ou overdue"),
                "category" to prop("string", "Ex.: Trabalho, Pessoal, Estudos, Saúde, Finanças, Geral"),
                "priority" to prop("string", "LOW, MEDIUM, HIGH ou URGENT"),
                "date" to prop("string", "Filtrar por data (YYYY-MM-DD)")
            )
        ))
        add(toolDef(
            name = "create_task",
            description = "Cria uma nova tarefa local e atualiza imediatamente o widget da tela inicial.",
            properties = mapOf(
                "title" to prop("string", "Título da tarefa"),
                "notes" to prop("string", "Observações opcionais"),
                "due_date" to prop("string", "Data de vencimento (YYYY-MM-DD)"),
                "due_time" to prop("string", "Horário (HH:mm)"),
                "priority" to prop("string", "LOW, MEDIUM, HIGH ou URGENT"),
                "category" to prop("string", "Categoria (ex.: Trabalho, Pessoal)")
            ),
            required = listOf("title")
        ))
        add(toolDef(
            name = "update_task",
            description = "Atualiza campos de uma tarefa existente pelo ID e atualiza o widget.",
            properties = mapOf(
                "id" to prop("integer", "ID da tarefa"),
                "title" to prop("string", "Novo título"),
                "notes" to prop("string", "Novas notas"),
                "due_date" to prop("string", "Nova data (YYYY-MM-DD) ou null"),
                "due_time" to prop("string", "Novo horário (HH:mm) ou null"),
                "priority" to prop("string", "LOW, MEDIUM, HIGH ou URGENT"),
                "category" to prop("string", "Nova categoria"),
                "is_completed" to prop("boolean", "Status de conclusão")
            ),
            required = listOf("id")
        ))
        add(toolDef(
            name = "complete_task",
            description = "Marca ou desmarca uma tarefa como concluída e atualiza o widget.",
            properties = mapOf(
                "id" to prop("integer", "ID da tarefa"),
                "completed" to prop("boolean", "true para concluir (padrão), false para reabrir")
            ),
            required = listOf("id")
        ))
        add(toolDef(
            name = "delete_task",
            description = "Remove uma tarefa local pelo ID e atualiza o widget.",
            properties = mapOf(
                "id" to prop("integer", "ID da tarefa")
            ),
            required = listOf("id")
        ))
        add(toolDef(
            name = "get_categories",
            description = "Retorna todas as categorias de tarefas com contagem de pendentes e concluídas.",
            properties = emptyMap()
        ))
    }

    private fun toolDef(
        name: String,
        description: String,
        properties: Map<String, JsonObject>,
        required: List<String> = emptyList()
    ): JsonObject = buildJsonObject {
        put("name", name)
        put("description", description)
        put("inputSchema", buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject {
                properties.forEach { (k, v) -> put(k, v) }
            })
            if (required.isNotEmpty()) {
                put("required", buildJsonArray { required.forEach { add(JsonPrimitive(it)) } })
            }
        })
    }

    private fun prop(type: String, description: String): JsonObject = buildJsonObject {
        put("type", type)
        put("description", description)
    }

    private fun toolOk(payload: JsonObject, summary: String): Triple<JsonObject, String, Boolean> {
        val result = buildJsonObject {
            put("content", buildJsonArray {
                add(buildJsonObject {
                    put("type", "text")
                    put("text", payload.toString())
                })
            })
            put("structuredContent", payload)
            put("isError", false)
        }
        return Triple(result, summary, false)
    }

    private fun toolError(message: String): Triple<JsonObject, String, Boolean> {
        val result = buildJsonObject {
            put("content", buildJsonArray {
                add(buildJsonObject {
                    put("type", "text")
                    put("text", message)
                })
            })
            put("isError", true)
        }
        return Triple(result, message, true)
    }

    private fun jsonRpcResult(id: JsonElement, result: JsonObject): String {
        return buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("result", result)
        }.toString()
    }

    private fun jsonRpcError(id: JsonElement, code: Int, message: String): String {
        return buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("error", buildJsonObject {
                put("code", code)
                put("message", message)
            })
        }.toString()
    }

    private fun CalendarEvent.toJson(): JsonObject = buildJsonObject {
        put("id", eventId)
        put("calendar_id", calendarId)
        put("calendar_name", calendarName)
        put("account_name", accountName)
        put("is_google_calendar", isGoogleCalendar)
        put("title", title)
        put("description", description)
        put("location", location)
        put("all_day", allDay)
        put("date", startLocalDate().toString())
        put("start", startZoned().format(isoDateTimeFormatter))
        put("end", endZoned().format(isoDateTimeFormatter))
    }

    private fun TaskEntity.toJson(): JsonObject = buildJsonObject {
        put("id", id)
        put("title", title)
        put("notes", notes)
        if (dueDateIso == null) put("due_date", JsonNull) else put("due_date", dueDateIso)
        if (dueTimeIso == null) put("due_time", JsonNull) else put("due_time", dueTimeIso)
        put("priority", priority.name)
        put("priority_label", priority.label)
        put("category", category)
        put("is_completed", isCompleted)
        put("is_overdue", isOverdue())
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull ?: str(key)?.toLongOrNull()

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull ?: str(key)?.toIntOrNull()

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull ?: str(key)?.toBooleanStrictOrNull()

    companion object {
        const val LATEST_PROTOCOL_VERSION = "2025-03-26"
        val SUPPORTED_PROTOCOLS = setOf("2025-03-26", "2024-11-05")
    }
}
