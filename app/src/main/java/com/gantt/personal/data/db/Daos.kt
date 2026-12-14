package com.gantt.personal.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GroupDao {
    @Query("SELECT * FROM groups ORDER BY position, id")
    fun observeAll(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM groups ORDER BY position, id")
    suspend fun all(): List<GroupEntity>

    @Query("SELECT * FROM groups WHERE id = :id")
    suspend fun byId(id: Long): GroupEntity?

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM groups")
    suspend fun nextPosition(): Int

    @Insert
    suspend fun insert(g: GroupEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<GroupEntity>)

    @Update
    suspend fun update(g: GroupEntity)

    @Update
    suspend fun updateAll(list: List<GroupEntity>)

    @Delete
    suspend fun delete(g: GroupEntity)

    @Query("UPDATE groups SET collapsed = :collapsed WHERE archived = 0")
    suspend fun setAllCollapsed(collapsed: Boolean)

    @Query("DELETE FROM groups")
    suspend fun deleteAll()
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY position, id")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY position, id")
    suspend fun all(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun byId(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE group_id = :groupId ORDER BY position, id")
    suspend fun byGroup(groupId: Long): List<TaskEntity>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM tasks WHERE group_id = :groupId")
    suspend fun nextPosition(groupId: Long): Int

    @Insert
    suspend fun insert(t: TaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<TaskEntity>)

    @Update
    suspend fun update(t: TaskEntity)

    @Update
    suspend fun updateAll(list: List<TaskEntity>)

    @Delete
    suspend fun delete(t: TaskEntity)

    @Query("DELETE FROM tasks")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM tasks")
    suspend fun count(): Int
}

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM annotations ORDER BY day, created_at")
    fun observeAll(): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations ORDER BY day, created_at")
    suspend fun all(): List<AnnotationEntity>

    @Query("SELECT * FROM annotations WHERE task_id = :taskId ORDER BY day, created_at")
    suspend fun byTask(taskId: Long): List<AnnotationEntity>

    @Insert
    suspend fun insert(a: AnnotationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<AnnotationEntity>)

    @Update
    suspend fun update(a: AnnotationEntity)

    @Delete
    suspend fun delete(a: AnnotationEntity)

    @Query("DELETE FROM annotations")
    suspend fun deleteAll()
}

@Dao
interface TaskEventDao {
    @Query("SELECT * FROM task_events ORDER BY timestamp")
    fun observeAll(): Flow<List<TaskEventEntity>>

    @Query("SELECT * FROM task_events ORDER BY timestamp")
    suspend fun all(): List<TaskEventEntity>

    @Query("SELECT * FROM task_events WHERE task_id = :taskId ORDER BY timestamp")
    suspend fun byTask(taskId: Long): List<TaskEventEntity>

    @Query("SELECT * FROM task_events WHERE task_id = :taskId AND kind = :kind ORDER BY timestamp DESC LIMIT 1")
    suspend fun lastOfKind(taskId: Long, kind: String): TaskEventEntity?

    @Insert
    suspend fun insert(e: TaskEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<TaskEventEntity>)

    @Update
    suspend fun update(e: TaskEventEntity)

    @Delete
    suspend fun delete(e: TaskEventEntity)

    @Query("DELETE FROM task_events")
    suspend fun deleteAll()
}
