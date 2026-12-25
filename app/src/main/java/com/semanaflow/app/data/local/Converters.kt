package com.semanaflow.app.data.local

import androidx.room.TypeConverter
import com.semanaflow.app.data.model.TaskPriority

class Converters {
    @TypeConverter
    fun fromPriority(priority: TaskPriority): String = priority.name

    @TypeConverter
    fun toPriority(value: String): TaskPriority = TaskPriority.fromString(value)
}
