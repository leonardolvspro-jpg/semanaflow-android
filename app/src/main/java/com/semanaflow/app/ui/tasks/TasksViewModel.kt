package com.semanaflow.app.ui.tasks

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.semanaflow.app.SemanaFlowApp
import com.semanaflow.app.data.model.TaskEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class TaskFilter(val label: String) {
    ALL("Todas"),
    TODAY("Hoje"),
    UPCOMING("Próximas"),
    OVERDUE("Atrasadas"),
    COMPLETED("Concluídas")
}

enum class TaskSort(val label: String) {
    DUE_DATE("Data"),
    PRIORITY("Prioridade"),
    NEWEST("Recentes")
}

data class TasksUiState(
    val allTasks: List<TaskEntity> = emptyList(),
    val visibleTasks: List<TaskEntity> = emptyList(),
    val selectedFilter: TaskFilter = TaskFilter.ALL,
    val selectedCategory: String? = null,
    val searchQuery: String = "",
    val sort: TaskSort = TaskSort.DUE_DATE,
    val pendingCount: Int = 0,
    val todayCount: Int = 0,
    val overdueCount: Int = 0,
    val completedCount: Int = 0
)

class TasksViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = (application as SemanaFlowApp).taskRepository

    private val _filter = MutableStateFlow(TaskFilter.ALL)
    private val _category = MutableStateFlow<String?>(null)
    private val _query = MutableStateFlow("")
    private val _sort = MutableStateFlow(TaskSort.DUE_DATE)

    val uiState: StateFlow<TasksUiState> = combine(
        repo.observeAll(),
        _filter,
        _category,
        _query,
        _sort
    ) { all, filter, category, query, sort ->
        val today = LocalDate.now()
        val filtered = all.filter { task ->
            val filterMatch = when (filter) {
                TaskFilter.ALL -> !task.isCompleted
                TaskFilter.TODAY -> !task.isCompleted && task.isDueToday(today)
                TaskFilter.UPCOMING -> !task.isCompleted && (task.dueDateOrNull()?.isAfter(today) == true)
                TaskFilter.OVERDUE -> task.isOverdue(today)
                TaskFilter.COMPLETED -> task.isCompleted
            }
            val catMatch = category == null || task.category.equals(category, ignoreCase = true)
            val queryMatch = query.isBlank() ||
                task.title.contains(query, ignoreCase = true) ||
                task.notes.contains(query, ignoreCase = true) ||
                task.category.contains(query, ignoreCase = true)
            filterMatch && catMatch && queryMatch
        }

        val sorted = when (sort) {
            TaskSort.DUE_DATE -> filtered.sortedWith(
                compareBy<TaskEntity> { it.isCompleted }
                    .thenBy { it.dueDateIso ?: "9999-99-99" }
                    .thenBy { it.dueTimeIso ?: "99:99" }
                    .thenByDescending { it.priority.sortOrder }
            )
            TaskSort.PRIORITY -> filtered.sortedWith(
                compareBy<TaskEntity> { it.isCompleted }
                    .thenByDescending { it.priority.sortOrder }
                    .thenBy { it.dueDateIso ?: "9999-99-99" }
            )
            TaskSort.NEWEST -> filtered.sortedWith(
                compareBy<TaskEntity> { it.isCompleted }
                    .thenByDescending { it.createdAt }
            )
        }

        TasksUiState(
            allTasks = all,
            visibleTasks = sorted,
            selectedFilter = filter,
            selectedCategory = category,
            searchQuery = query,
            sort = sort,
            pendingCount = all.count { !it.isCompleted },
            todayCount = all.count { !it.isCompleted && it.isDueToday(today) },
            overdueCount = all.count { it.isOverdue(today) },
            completedCount = all.count { it.isCompleted }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TasksUiState()
    )

    fun setFilter(filter: TaskFilter) {
        _filter.value = filter
    }

    fun toggleCategory(category: String) {
        _category.value = if (_category.value == category) null else category
    }

    fun setSearchQuery(query: String) {
        _query.value = query
    }

    fun setSort(sort: TaskSort) {
        _sort.value = sort
    }

    fun toggleCompleted(task: TaskEntity) {
        viewModelScope.launch {
            repo.setCompleted(task.id, !task.isCompleted)
        }
    }

    fun saveTask(task: TaskEntity) {
        viewModelScope.launch {
            if (task.id == 0L) repo.create(task) else repo.update(task)
        }
    }

    fun deleteTask(task: TaskEntity) {
        viewModelScope.launch {
            repo.deleteById(task.id)
        }
    }
}
