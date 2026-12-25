package com.semanaflow.app.data.repository

import com.semanaflow.app.data.local.AppPreferences
import com.semanaflow.app.data.local.TaskDao
import com.semanaflow.app.data.model.TaskCategory
import com.semanaflow.app.data.model.TaskEntity
import com.semanaflow.app.data.model.TaskPriority
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface TaskDataSource {
    fun observeAll(): Flow<List<TaskEntity>>
    suspend fun getAll(): List<TaskEntity>
    suspend fun getById(id: Long): TaskEntity?
    suspend fun getBetweenDates(startDate: LocalDate, endDate: LocalDate): List<TaskEntity>
    suspend fun getForDate(date: LocalDate): List<TaskEntity>
    suspend fun create(task: TaskEntity): Long
    suspend fun update(task: TaskEntity): Boolean
    suspend fun setCompleted(id: Long, completed: Boolean): Boolean
    suspend fun deleteById(id: Long): Boolean
}

class TaskRepository(
    private val taskDao: TaskDao,
    private val preferences: AppPreferences,
    private val onTasksChanged: suspend () -> Unit = {}
) : TaskDataSource {

    override fun observeAll(): Flow<List<TaskEntity>> = taskDao.observeAll()

    override suspend fun getAll(): List<TaskEntity> = taskDao.getAll()

    override suspend fun getById(id: Long): TaskEntity? = taskDao.getById(id)

    override suspend fun getBetweenDates(startDate: LocalDate, endDate: LocalDate): List<TaskEntity> {
        return taskDao.getBetweenDates(startDate.toString(), endDate.toString())
    }

    override suspend fun getForDate(date: LocalDate): List<TaskEntity> {
        return taskDao.getForDate(date.toString())
    }

    override suspend fun create(task: TaskEntity): Long {
        val now = System.currentTimeMillis()
        val id = taskDao.insert(task.copy(createdAt = now, updatedAt = now))
        onTasksChanged()
        return id
    }

    override suspend fun update(task: TaskEntity): Boolean {
        val existing = taskDao.getById(task.id) ?: return false
        taskDao.update(task.copy(createdAt = existing.createdAt, updatedAt = System.currentTimeMillis()))
        onTasksChanged()
        return true
    }

    override suspend fun setCompleted(id: Long, completed: Boolean): Boolean {
        val updated = taskDao.setCompleted(id, completed) > 0
        if (updated) {
            onTasksChanged()
        }
        return updated
    }

    override suspend fun deleteById(id: Long): Boolean {
        val deleted = taskDao.deleteById(id) > 0
        if (deleted) {
            onTasksChanged()
        }
        return deleted
    }

    suspend fun seedInitialTasksIfNeeded() {
        if (preferences.isSampleTasksSeeded()) return
        if (taskDao.count() == 0) {
            val today = LocalDate.now()
            val samples = listOf(
                TaskEntity(
                    title = "Conectar Google Agenda nas permissões",
                    notes = "Toque no banner da aba Semana para exibir seus compromissos reais.",
                    dueDateIso = today.toString(),
                    dueTimeIso = "09:30",
                    priority = TaskPriority.HIGH,
                    category = TaskCategory.GENERAL.label
                ),
                TaskEntity(
                    title = "Adicionar widget interativo na tela inicial",
                    notes = "Pressione a tela inicial → Widgets → SemanaFlow.",
                    dueDateIso = today.toString(),
                    dueTimeIso = "11:00",
                    priority = TaskPriority.MEDIUM,
                    category = TaskCategory.PERSONAL.label
                ),
                TaskEntity(
                    title = "Revisar planejamento da semana",
                    notes = "Ajustar prioridades e blocos de foco.",
                    dueDateIso = today.plusDays(1).toString(),
                    dueTimeIso = "14:00",
                    priority = TaskPriority.MEDIUM,
                    category = TaskCategory.WORK.label
                ),
                TaskEntity(
                    title = "Testar conexão MCP com meu agente de IA",
                    notes = "Abra a aba IA / MCP, inicie o servidor e copie a configuração JSON.",
                    dueDateIso = today.plusDays(2).toString(),
                    priority = TaskPriority.LOW,
                    category = TaskCategory.STUDY.label
                )
            )
            taskDao.insertAll(samples)
        }
        preferences.markSampleTasksSeeded()
        onTasksChanged()
    }
}
