package com.semanaflow.app.mcp

import kotlinx.serialization.Serializable

@Serializable
data class McpLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val method: String,
    val detail: String,
    val httpStatus: Int,
    val durationMs: Long,
    val isError: Boolean = false
)

data class McpServerStatus(
    val isRunning: Boolean = false,
    val host: String = "127.0.0.1",
    val port: Int = 8765,
    val allowLan: Boolean = false,
    val displayIp: String = "127.0.0.1",
    val startedAtMillis: Long? = null,
    val totalRequests: Long = 0,
    val lastError: String? = null
) {
    val endpointUrl: String
        get() = "http://$displayIp:$port/mcp"
}

data class McpToolDescriptor(
    val name: String,
    val title: String,
    val description: String,
    val category: String
)

object McpToolCatalog {
    val tools: List<McpToolDescriptor> = listOf(
        McpToolDescriptor("list_calendars", "Listar agendas", "Lista todas as agendas (incluindo Google Agenda) sincronizadas no aparelho.", "Agenda"),
        McpToolDescriptor("get_events", "Buscar eventos", "Busca compromissos entre start_date e end_date (YYYY-MM-DD).", "Agenda"),
        McpToolDescriptor("get_week_agenda", "Resumo da semana", "Retorna todos os eventos e tarefas da semana informada.", "Agenda & Tarefas"),
        McpToolDescriptor("create_event", "Criar evento", "Cria um novo compromisso em uma agenda com permissão de escrita.", "Agenda"),
        McpToolDescriptor("list_tasks", "Listar tarefas", "Lista tarefas filtrando por status, categoria, prioridade ou data.", "Tarefas"),
        McpToolDescriptor("create_task", "Criar tarefa", "Adiciona uma nova tarefa local e atualiza o widget.", "Tarefas"),
        McpToolDescriptor("update_task", "Atualizar tarefa", "Atualiza título, notas, data, hora, prioridade ou categoria.", "Tarefas"),
        McpToolDescriptor("complete_task", "Concluir tarefa", "Marca ou desmarca uma tarefa como concluída e atualiza o widget.", "Tarefas"),
        McpToolDescriptor("delete_task", "Excluir tarefa", "Remove permanentemente uma tarefa pelo ID.", "Tarefas"),
        McpToolDescriptor("get_categories", "Categorias", "Retorna categorias de tarefas com contagem de pendentes e concluídas.", "Tarefas")
    )
}
