package com.semanaflow.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.semanaflow.app.SemanaFlowApp
import com.semanaflow.app.data.model.DeviceCalendar
import com.semanaflow.app.ui.theme.SemanaFlowTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var widgetKindKey: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        widgetKindKey = intent?.getStringExtra(EXTRA_WIDGET_KIND)

        // Default to CANCELED in case the user backs out during initial placement
        setResult(RESULT_CANCELED)

        setContent {
            SemanaFlowTheme {
                WidgetConfigScreen(
                    app = application as SemanaFlowApp,
                    appWidgetId = appWidgetId,
                    explicitKindKey = widgetKindKey,
                    onCancel = { finish() },
                    onSaved = {
                        val resultValue = Intent().apply {
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        }
                        setResult(RESULT_OK, resultValue)
                        finish()
                    }
                )
            }
        }
    }

    companion object {
        const val EXTRA_WIDGET_KIND = "extra_widget_kind"
    }
}

private data class ViewModeOption(
    val mode: String,
    val label: String
)

private val viewModeOptions = listOf(
    ViewModeOption(WidgetStateKeys.MODE_WEEK_GRID, "Semanal"),
    ViewModeOption(WidgetStateKeys.MODE_MONTH_GRID, "Mensal"),
    ViewModeOption(WidgetStateKeys.MODE_WEEK_COMBO, "Semana + Tarefas"),
    ViewModeOption(WidgetStateKeys.MODE_WEEK, "Lista"),
    ViewModeOption(WidgetStateKeys.MODE_TODAY, "Hoje"),
    ViewModeOption(WidgetStateKeys.MODE_TASKS_ONLY, "Só Tarefas")
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WidgetConfigScreen(
    app: SemanaFlowApp,
    appWidgetId: Int,
    explicitKindKey: String?,
    onCancel: () -> Unit,
    onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(WidgetSettings()) }
    var resolvedKind by remember { mutableStateOf(WidgetKind.WEEK_GRID) }
    var calendars by remember { mutableStateOf<List<DeviceCalendar>>(emptyList()) }
    var selectedCalendarIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var hasCalendarPerm by remember { mutableStateOf(false) }

    LaunchedEffect(appWidgetId) {
        withContext(Dispatchers.IO) {
            val manager = GlanceAppWidgetManager(app)
            val glanceId = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                runCatching { manager.getGlanceIdBy(appWidgetId) }.getOrNull()
            } else null

            val kind = if (glanceId != null) {
                resolveWidgetKind(app, glanceId, explicitKindKey)
            } else {
                WidgetKind.fromKey(explicitKindKey) ?: WidgetKind.WEEK_GRID
            }

            val loadedSettings = if (glanceId != null) {
                val prefs = getAppWidgetState(app, PreferencesGlanceStateDefinition, glanceId)
                WidgetStateKeys.readSettings(prefs, kind.defaultMode)
            } else {
                WidgetSettings(mode = kind.defaultMode, prevMode = kind.defaultMode)
            }

            val perm = app.calendarRepository.hasReadPermission()
            val cals = if (perm) app.calendarRepository.getCalendars() else emptyList()
            val savedIds = app.preferences.selectedCalendarIds.first()
            val initialSelected = savedIds ?: cals.filter { it.isVisible }.map { it.id }.toSet()

            withContext(Dispatchers.Main) {
                resolvedKind = kind
                settings = loadedSettings
                hasCalendarPerm = perm
                calendars = cals
                selectedCalendarIds = initialSelected
                loaded = true
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configurações do Widget") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(1f),
                        enabled = !saving
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            if (saving) return@Button
                            saving = true
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    if (hasCalendarPerm && calendars.isNotEmpty()) {
                                        app.preferences.setSelectedCalendarIds(selectedCalendarIds)
                                    }
                                    val manager = GlanceAppWidgetManager(app)
                                    val glanceId = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                                        runCatching { manager.getGlanceIdBy(appWidgetId) }.getOrNull()
                                    } else null

                                    if (glanceId != null) {
                                        updateAppWidgetState(app, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                                            prefs.toMutablePreferences().apply {
                                                WidgetStateKeys.writeSettings(this, settings)
                                            }
                                        }
                                        updateWidgetByKind(app, glanceId, resolvedKind)
                                    } else {
                                        WidgetRefreshHelper.refreshAll(app)
                                    }
                                }
                                onSaved()
                            }
                        },
                        modifier = Modifier.weight(1.4f),
                        enabled = loaded && !saving
                    ) {
                        Text(if (saving) "Salvando..." else "Salvar e aplicar")
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Live miniature preview
            WidgetPreviewCard(settings = settings)

            // 1. View mode
            ConfigSection(title = "Visualização") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    viewModeOptions.forEach { option ->
                        FilterChip(
                            selected = settings.mode == option.mode,
                            onClick = {
                                settings = settings.copy(
                                    mode = option.mode,
                                    prevMode = if (option.mode != WidgetStateKeys.MODE_TASKS_ONLY) {
                                        option.mode
                                    } else {
                                        settings.prevMode
                                    }
                                )
                            },
                            label = { Text(option.label) }
                        )
                    }
                }
            }

            // 2. Colors & Theme
            ConfigSection(title = "Cores e tema") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WidgetHeaderColor.entries.forEach { colorOption ->
                        val selected = settings.headerColor == colorOption
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                settings = settings.copy(headerColor = colorOption)
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(colorOption.dayHex))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = colorOption.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WidgetThemeMode.entries.forEach { theme ->
                        FilterChip(
                            selected = settings.themeMode == theme,
                            onClick = { settings = settings.copy(themeMode = theme) },
                            label = { Text(theme.label) }
                        )
                    }
                }
            }

            // 3. Visible days
            ConfigSection(title = "Dias visíveis") {
                SettingSwitchRow(
                    title = "Mostrar fins de semana (Sáb/Dom)",
                    subtitle = "Desative para mostrar apenas de segunda a sexta (5 colunas)",
                    checked = settings.showWeekends,
                    onCheckedChange = { settings = settings.copy(showWeekends = it) }
                )

                if (settings.showWeekends) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Início da semana",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !settings.startOnSunday,
                            onClick = { settings = settings.copy(startOnSunday = false) },
                            label = { Text("Segunda (Seg–Dom)") }
                        )
                        FilterChip(
                            selected = settings.startOnSunday,
                            onClick = { settings = settings.copy(startOnSunday = true) },
                            label = { Text("Domingo (Dom–Sáb)") }
                        )
                    }
                }
            }

            // 4. Row counts
            ConfigSection(title = "Quantidade de linhas") {
                Text(
                    text = "Linhas por dia na visão semanal",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (2..6).forEach { rows ->
                        FilterChip(
                            selected = settings.gridRows == rows,
                            onClick = { settings = settings.copy(gridRows = rows) },
                            label = { Text("$rows") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Eventos por dia na visão mensal",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..3).forEach { rows ->
                        FilterChip(
                            selected = settings.monthEventRows == rows,
                            onClick = { settings = settings.copy(monthEventRows = rows) },
                            label = { Text("$rows") }
                        )
                    }
                }
            }

            // 5. Grid lines, tasks, and typography
            ConfigSection(title = "Grade e aparência") {
                SettingSwitchRow(
                    title = "Linhas horizontais",
                    subtitle = "Exibe linhas horizontais separando dias e faixas de eventos",
                    checked = settings.showHorizontalLines,
                    onCheckedChange = { settings = settings.copy(showHorizontalLines = it) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                SettingSwitchRow(
                    title = "Linhas verticais",
                    subtitle = "Exibe divisórias verticais entre as colunas dos dias",
                    checked = settings.showVerticalLines,
                    onCheckedChange = { settings = settings.copy(showVerticalLines = it) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                SettingSwitchRow(
                    title = "Mostrar tarefas na grade",
                    subtitle = "Exibe tarefas com data dentro das células do calendário",
                    checked = settings.showTasksInGrid,
                    onCheckedChange = { settings = settings.copy(showTasksInGrid = it) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Tamanho da fonte",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WidgetFontScale.entries.forEach { scale ->
                        FilterChip(
                            selected = settings.fontScale == scale,
                            onClick = { settings = settings.copy(fontScale = scale) },
                            label = { Text(scale.label) }
                        )
                    }
                }
            }

            // 6. Calendar selection (reuses app calendar filter)
            if (hasCalendarPerm && calendars.isNotEmpty()) {
                ConfigSection(title = "Agendas visíveis") {
                    calendars.forEach { cal ->
                        val checked = selectedCalendarIds.contains(cal.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedCalendarIds = if (checked) {
                                        selectedCalendarIds - cal.id
                                    } else {
                                        selectedCalendarIds + cal.id
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedCalendarIds = if (isChecked) {
                                        selectedCalendarIds + cal.id
                                    } else {
                                        selectedCalendarIds - cal.id
                                    }
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(cal.colorInt))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cal.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (cal.accountName.isNotBlank()) {
                                    Text(
                                        text = cal.accountName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ConfigSection(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun WidgetPreviewCard(settings: WidgetSettings) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (settings.themeMode) {
        WidgetThemeMode.DARK -> true
        WidgetThemeMode.LIGHT -> false
        WidgetThemeMode.SYSTEM -> systemDark
    }
    val headerBg = Color(if (useDark) settings.headerColor.nightHex else settings.headerColor.dayHex)
    val surfaceBg = if (useDark) Color(0xFF161C27) else Color(0xFFFFFFFF)
    val lineColor = if (useDark) Color(0xFF334155) else Color(0xFF94A3B8)
    val textPrimary = if (useDark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
    val weekdays = when {
        !settings.showWeekends -> listOf("SEG.", "TER.", "QUA.", "QUI.", "SEX.")
        settings.startOnSunday -> listOf("DOM.", "SEG.", "TER.", "QUA.", "QUI.", "SEX.", "SÁB.")
        else -> listOf("SEG.", "TER.", "QUA.", "QUI.", "SEX.", "SÁB.", "DOM.")
    }
    val previewRows = when (settings.mode) {
        WidgetStateKeys.MODE_MONTH_GRID -> 3
        else -> settings.gridRows.coerceIn(2, 4)
    }
    val previewTitle = when (settings.mode) {
        WidgetStateKeys.MODE_MONTH_GRID -> "Dezembro 2026"
        WidgetStateKeys.MODE_TASKS_ONLY -> "Tarefas (3)"
        else -> "21–27 dez"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = surfaceBg,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp
    ) {
        Column {
            // Header preview
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .background(headerBg)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.weight(1f))
                if (settings.mode != WidgetStateKeys.MODE_TASKS_ONLY) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x2EFFFFFF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = previewTitle,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x2EFFFFFF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Text(text = previewTitle, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(if (settings.mode == WidgetStateKeys.MODE_TASKS_ONLY) 0x4DFFFFFF else 0x2EFFFFFF)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (settings.mode == WidgetStateKeys.MODE_TASKS_ONLY) {
                            Icons.Rounded.CalendarMonth
                        } else {
                            Icons.Rounded.Checklist
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (settings.mode != WidgetStateKeys.MODE_TASKS_ONLY) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    weekdays.forEachIndexed { idx, label ->
                        Text(
                            text = label,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (idx == 4) Color(0xFF3B82F6) else textPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                repeat(previewRows) { r ->
                    if (settings.showHorizontalLines) {
                        HorizontalDivider(thickness = 1.dp, color = lineColor)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        weekdays.forEachIndexed { c, _ ->
                            if (c > 0 && settings.showVerticalLines) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(22.dp)
                                        .background(lineColor)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (r == 0 && c == 3) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Color(0xFF0B8043))
                                    )
                                } else if (r == 1 && c == 4) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Color(0xFF039BE5))
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Enviar relatório", "Revisar agenda").forEach { title ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .border(1.5.dp, Color(0xFF64748B), RoundedCornerShape(4.dp))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = title, color = textPrimary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
