package com.semanaflow.app.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.semanaflow.app.data.model.TaskCategory
import com.semanaflow.app.data.model.TaskEntity
import com.semanaflow.app.data.model.TaskPriority
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheet(
    initialTask: TaskEntity? = null,
    defaultDate: LocalDate? = LocalDate.now(),
    onDismiss: () -> Unit,
    onSave: (TaskEntity) -> Unit,
    onDelete: ((TaskEntity) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val ptBr = remember { Locale("pt", "BR") }
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy", ptBr) }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }

    var title by remember { mutableStateOf(initialTask?.title.orEmpty()) }
    var notes by remember { mutableStateOf(initialTask?.notes.orEmpty()) }
    var selectedDate by remember {
        mutableStateOf(
            if (initialTask != null) initialTask.dueDateOrNull() else defaultDate
        )
    }
    var selectedTime by remember { mutableStateOf(initialTask?.dueTimeOrNull()) }
    var priority by remember { mutableStateOf(initialTask?.priority ?: TaskPriority.MEDIUM) }
    var category by remember { mutableStateOf(initialTask?.category ?: TaskCategory.GENERAL.label) }
    var titleError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (initialTask == null) "Nova tarefa" else "Editar tarefa",
                    style = MaterialTheme.typography.titleLarge
                )
                if (initialTask != null && onDelete != null) {
                    IconButton(onClick = {
                        onDelete(initialTask)
                        onDismiss()
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Excluir tarefa",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    if (titleError && it.isNotBlank()) titleError = false
                },
                label = { Text("O que precisa fazer?") },
                isError = titleError,
                supportingText = if (titleError) {
                    { Text("Digite um título para a tarefa.") }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notas / detalhes (opcional)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text("Data e horário", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        val ref = selectedDate ?: LocalDate.now()
                        DatePickerDialog(
                            context,
                            { _, y, m, d -> selectedDate = LocalDate.of(y, m + 1, d) },
                            ref.year, ref.monthValue - 1, ref.dayOfMonth
                        ).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(selectedDate?.format(dateFmt) ?: "Sem data")
                }
                OutlinedButton(
                    onClick = {
                        val ref = selectedTime ?: LocalTime.of(9, 0)
                        TimePickerDialog(
                            context,
                            { _, h, min -> selectedTime = LocalTime.of(h, min) },
                            ref.hour, ref.minute, true
                        ).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(selectedTime?.format(timeFmt) ?: "Sem hora")
                }
            }
            if (selectedDate != null || selectedTime != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selectedDate != null) {
                        TextButton(onClick = {
                            selectedDate = null
                            selectedTime = null
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Limpar data")
                        }
                    }
                    if (selectedTime != null) {
                        TextButton(onClick = { selectedTime = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Limpar hora")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Prioridade", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TaskPriority.entries.forEach { option ->
                    FilterChip(
                        selected = priority == option,
                        onClick = { priority = option },
                        label = { Text(option.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Categoria", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TaskCategory.defaultLabels.forEach { label ->
                    FilterChip(
                        selected = category == label,
                        onClick = { category = label },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancelar")
                }
                Button(
                    onClick = {
                        if (title.isBlank()) {
                            titleError = true
                            return@Button
                        }
                        val task = (initialTask ?: TaskEntity(title = title.trim())).copy(
                            title = title.trim(),
                            notes = notes.trim(),
                            dueDateIso = selectedDate?.toString(),
                            dueTimeIso = selectedTime?.format(timeFmt),
                            priority = priority,
                            category = category
                        )
                        onSave(task)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (initialTask == null) "Criar tarefa" else "Salvar")
                }
            }
        }
    }
}
