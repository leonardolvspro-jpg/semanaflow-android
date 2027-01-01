# SemanaFlow (Android)

> **[Baixar SemanaFlow-v1.0.0.apk (2,3 MB)](https://github.com/leonardolvspro-jpg/semanaflow-android/raw/main/releases/SemanaFlow-v1.0.0.apk)** — instale direto no seu celular Android (Android 8.0+).

App Android nativo de calendário (**Kotlin + Jetpack Compose + Material 3 + Jetpack Glance**) com:

- **Integração nativa com Google Agenda (`CalendarContract`)**: lê automaticamente todas as contas Google sincronizadas no aparelho (sem precisar configurar OAuth/Google Cloud), expande eventos recorrentes, permite escolher quais agendas exibir e criar novos compromissos.
- **Visão Semanal (`Semana`)**: tira interativa Seg–Dom com indicadores de compromissos e tarefas, alternância entre **Agenda da Semana** (cards agrupados com eventos + tarefas concluíveis) e **Grade Horária** (06:00–23:00 com linha do horário atual).
- **Aba de Tarefas (`Tarefas`)**: banco local **Room** com título, notas, data/horário, prioridade (`Baixa`, `Média`, `Alta`, `Urgente`), categorias, filtros (`Todas`, `Hoje`, `Próximas`, `Atrasadas`, `Concluídas`), busca, ordenação e sincronização imediata com o widget.
- **Widgets Interativos (`Jetpack Glance`)**:
  - **Configurações por widget** (botão `⚙`): visualização (**Semanal**, **Mensal**, **Semana + Tarefas**, **Lista**, **Hoje** ou **Só Tarefas**), 6 cores de cabeçalho, tema (**Sistema / Claro / Escuro**), dias visíveis (mostrar/ocultar fins de semana e início em segunda ou domingo), quantidade de linhas (2–6 semanal / 1–3 mensal), linhas horizontais e verticais, tarefas na grade, tamanho da fonte e filtro de agendas — com prévia em tempo real
  - **Botão alternador de Tarefas** no cabeçalho: alterna direto para a aba interativa de tarefas (com checkboxes e filtro `Todas / Hoje / Semana`) e, ao tocar novamente, retorna para a visão semanal/mensal anterior
  - **Navegação reforçada** (`‹` / `›` maiores, com área de toque destacada e ações dedicadas serializadas por mutex para evitar falhas em toques rápidos)
  - 3 widgets na tela inicial: **SemanaFlow · Agenda & Tarefas**, **SemanaFlow · Grade Semanal** e **SemanaFlow · Semana & Tarefas**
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
