package com.semanaflow.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val notes: String = "",
    val dueDateIso: String? = null, // yyyy-MM-dd
    val dueTimeIso: String? = null, // HH:mm
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val category: String = TaskCategory.GENERAL.label,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun dueDateOrNull(): LocalDate? = dueDateIso?.let {
        runCatching { LocalDate.parse(it) }.getOrNull()
    }

    fun dueTimeOrNull(): LocalTime? = dueTimeIso?.let {
        runCatching { LocalTime.parse(it, DateTimeFormatter.ofPattern("HH:mm")) }.getOrNull()
    }

    fun isOverdue(today: LocalDate = LocalDate.now()): Boolean {
        if (isCompleted) return false
        val date = dueDateOrNull() ?: return false
        return date.isBefore(today)
    }

    fun isDueToday(today: LocalDate = LocalDate.now()): Boolean {
        return dueDateOrNull() == today
    }
}
