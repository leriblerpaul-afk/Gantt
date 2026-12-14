package com.gantt.personal.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Les dates sont stockées en « epoch day » (nombre de jours depuis le 1/1/1970, date
 * calendaire locale) : aucun décalage lié aux fuseaux horaires n'est possible.
 */
@Entity(tableName = "groups")
data class GroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Couleur ARGB. */
    val color: Long,
    val position: Int,
    val collapsed: Boolean = false,
    val archived: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "tasks",
    foreignKeys = [ForeignKey(
        entity = GroupEntity::class,
        parentColumns = ["id"],
        childColumns = ["group_id"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("group_id")],
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "group_id") val groupId: Long,
    val title: String,
    @ColumnInfo(name = "start_day") val startDay: Long,
    @ColumnInfo(name = "end_day") val endDay: Long,
    /** 0..100 */
    val progress: Int = 0,
    val notes: String = "",
    val priority: Int = 0,
    /** Couleur personnalisée (ARGB), sinon celle du groupe. */
    val color: Long? = null,
    val blocked: Boolean = false,
    @ColumnInfo(name = "blocked_reason") val blockedReason: String = "",
    /** Date réelle d'achèvement, renseignée automatiquement au passage à 100 %. */
    @ColumnInfo(name = "completed_day") val completedDay: Long? = null,
    /** Rappel personnalisé facultatif. */
    @ColumnInfo(name = "reminder_day") val reminderDay: Long? = null,
    val position: Int,
    val archived: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "annotations",
    foreignKeys = [ForeignKey(
        entity = TaskEntity::class,
        parentColumns = ["id"],
        childColumns = ["task_id"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("task_id"), Index("day")],
)
data class AnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "task_id") val taskId: Long,
    val day: Long,
    val title: String,
    val comment: String = "",
    /** Code de [com.gantt.personal.domain.AnnotationType] ou null. */
    val type: String? = null,
    /** Avancement enregistré avec ce point, le cas échéant. */
    val progress: Int? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

/** Événements automatiques de l'historique : changements d'avancement ou de dates. */
@Entity(
    tableName = "task_events",
    foreignKeys = [ForeignKey(
        entity = TaskEntity::class,
        parentColumns = ["id"],
        childColumns = ["task_id"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("task_id")],
)
data class TaskEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "task_id") val taskId: Long,
    val day: Long,
    val timestamp: Long = System.currentTimeMillis(),
    /** "progress" | "dates" | "created" | "completed" */
    val kind: String,
    @ColumnInfo(name = "old_value") val oldValue: String = "",
    @ColumnInfo(name = "new_value") val newValue: String = "",
)

object EventKind {
    const val PROGRESS = "progress"
    const val DATES = "dates"
    const val CREATED = "created"
}
