# SemanaFlow (Android)

> **[Baixar SemanaFlow-v1.0.0.apk (2,3 MB)](https://github.com/leonardolvspro-jpg/semanaflow-android/raw/main/releases/SemanaFlow-v1.0.0.apk)** — instale direto no seu celular Android (Android 8.0+).

App Android nativo de calendário (**Kotlin + Jetpack Compose + Material 3 + Jetpack Glance**) com:

- **Integração nativa com Google Agenda (`CalendarContract`)**: lê automaticamente todas as contas Google sincronizadas no aparelho (sem precisar configurar OAuth/Google Cloud), expande eventos recorrentes, permite escolher quais agendas exibir e criar novos compromissos.
- **Visão Semanal (`Semana`)**: tira interativa Seg–Dom com indicadores de compromissos e tarefas, alternância entre **Agenda da Semana** (cards agrupados com eventos + tarefas concluíveis) e **Grade Horária** (06:00–23:00 com linha do horário atual).
- **Aba de Tarefas (`Tarefas`)**: banco local **Room** com título, notas, data/horário, prioridade (`Baixa`, `Média`, `Alta`, `Urgente`), categorias, filtros (`Todas`, `Hoje`, `Próximas`, `Atrasadas`, `Concluídas`), busca, ordenação e sincronização imediata com o widget.
- **Widgets Interativos (`Jetpack Glance`)**:
  - Marcar tarefas como concluídas direto da tela inicial
  - Navegar entre dias/semanas (`‹`, `Hoje`, `›`) e atualizar (`↻`)
  - Alternar entre **Hoje + Tarefas**, **Lista da Semana**, **Grade Semanal** (7 colunas Seg–Dom com linhas horizontais e verticais alinhadas) e **Semana & Tarefas** (grade semanal em cima + aba interativa de tarefas embaixo)
  - Widget dedicado **SemanaFlow · Grade Semanal** com linhas horizontais e verticais
  - Widget dedicado **SemanaFlow · Semana & Tarefas** (grade semanal + aba de tarefas com filtro `Todas / Hoje / Semana`, checkboxes e botão `+`)
  - Botão `+` rápido que abre o app direto na criação de nova tarefa
- **Servidor MCP embutido para Agentes de IA (`IA / MCP`)**:
  - Protocolo **MCP `2025-03-26` (Streamable HTTP / JSON-RPC 2.0)** em `POST /mcp`
  - Protegido por token Bearer (`Authorization: Bearer sf_...`)
  - Modo local (`127.0.0.1`) ou rede Wi-Fi local (`0.0.0.0`)
  - Serviço em primeiro plano (`McpServerService`) com notificação persistente e botão Parar
  - Configuração JSON pronta para copiar e botão de **Autoteste** integrado

## Ferramentas MCP expostas (10)

| Ferramenta | Descrição |
| --- | --- |
| `list_calendars` | Lista agendas Google e locais no aparelho |
| `get_events` | Busca eventos em um intervalo `start_date..end_date` |
| `get_week_agenda` | Retorna eventos e tarefas da semana informada |
| `create_event` | Cria compromisso em uma agenda com escrita |
| `list_tasks` | Lista tarefas por status, categoria, prioridade ou data |
| `create_task` | Cria tarefa local e atualiza o widget |
| `update_task` | Atualiza campos de uma tarefa existente |
| `complete_task` | Conclui ou reabre tarefa e atualiza o widget |
| `delete_task` | Exclui tarefa pelo ID |
| `get_categories` | Lista categorias com contagens |

### Recursos MCP (`resources/read`)

- `semanaflow://week/current`
- `semanaflow://tasks/today`
- `semanaflow://tasks/pending`

## Como compilar

```bash
gradle testDebugUnitTest assembleDebug
```

O APK de debug é gerado em `app/build/outputs/apk/debug/app-debug.apk`.
