package com.semanaflow.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.semanaflow.app.data.model.TaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, CASE WHEN dueDateIso IS NULL THEN 1 ELSE 0 END, dueDateIso ASC, dueTimeIso ASC, createdAt DESC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, CASE WHEN dueDateIso IS NULL THEN 1 ELSE 0 END, dueDateIso ASC, dueTimeIso ASC, createdAt DESC")
    suspend fun getAll(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE dueDateIso BETWEEN :startIso AND :endIso ORDER BY isCompleted ASC, dueDateIso ASC, dueTimeIso ASC")
    suspend fun getBetweenDates(startIso: String, endIso: String): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE dueDateIso = :dateIso ORDER BY isCompleted ASC, dueTimeIso ASC, createdAt DESC")
    suspend fun getForDate(dateIso: String): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 ORDER BY CASE WHEN dueDateIso IS NULL THEN 1 ELSE 0 END, dueDateIso ASC, dueTimeIso ASC")
    suspend fun getPending(): List<TaskEntity>

    @Query("SELECT COUNT(*) FROM tasks")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<TaskEntity>)

    @Update
    suspend fun update(task: TaskEntity)

    @Delete
    suspend fun delete(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("UPDATE tasks SET isCompleted = :completed, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean, updatedAt: Long = System.currentTimeMillis()): Int
}
