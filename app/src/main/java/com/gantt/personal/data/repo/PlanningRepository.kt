package com.gantt.personal.data.repo

import androidx.room.withTransaction
import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.data.db.EventKind
import com.gantt.personal.data.db.GanttDatabase
import com.gantt.personal.data.db.GroupEntity
import com.gantt.personal.data.db.TaskEntity
import com.gantt.personal.data.db.TaskEventEntity
import com.gantt.personal.domain.GroupPalette
import com.gantt.personal.domain.StatusRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Instantané complet des données, tel qu'observé par l'interface. */
data class Planning(
    val groups: List<GroupEntity> = emptyList(),
    val tasks: List<TaskEntity> = emptyList(),
    val annotationsByTask: Map<Long, List<AnnotationEntity>> = emptyMap(),
    val eventsByTask: Map<Long, List<TaskEventEntity>> = emptyMap(),
    val loaded: Boolean = false,
) {
    val tasksByGroup: Map<Long, List<TaskEntity>> by lazy { tasks.groupBy { it.groupId } }
    val groupById: Map<Long, GroupEntity> by lazy { groups.associateBy { it.id } }
    val taskById: Map<Long, TaskEntity> by lazy { tasks.associateBy { it.id } }
}

data class TaskSnapshot(
    val task: TaskEntity,
    val annotations: List<AnnotationEntity>,
    val events: List<TaskEventEntity>,
)

data class GroupSnapshot(val group: GroupEntity, val tasks: List<TaskSnapshot>)

/** Données complètes (sauvegarde / restauration). */
data class FullData(
    val groups: List<GroupEntity>,
    val tasks: List<TaskEntity>,
    val annotations: List<AnnotationEntity>,
    val events: List<TaskEventEntity>,
)

class PlanningRepository(private val db: GanttDatabase) {
    private val groups = db.groups()
    private val tasks = db.tasks()
    private val annotations = db.annotations()
    private val events = db.events()

    val planning: Flow<Planning> = combine(
        groups.observeAll(), tasks.observeAll(), annotations.observeAll(), events.observeAll(),
    ) { g, t, a, e ->
        Planning(g, t, a.groupBy { it.taskId }, e.groupBy { it.taskId }, loaded = true)
    }

    // ---------------------------------------------------------------- Groupes

    suspend fun createGroup(name: String, color: Long? = null): Long = db.withTransaction {
        val pos = groups.nextPosition()
        groups.insert(GroupEntity(name = name.trim(), color = color ?: GroupPalette.forIndex(pos), position = pos))
    }

    suspend fun updateGroup(g: GroupEntity) = groups.update(g)

    suspend fun setCollapsed(id: Long, collapsed: Boolean) {
        groups.byId(id)?.let { groups.update(it.copy(collapsed = collapsed)) }
    }

    suspend fun setAllCollapsed(collapsed: Boolean) = groups.setAllCollapsed(collapsed)

    suspend fun setGroupArchived(id: Long, archived: Boolean) {
        groups.byId(id)?.let { groups.update(it.copy(archived = archived)) }
    }

    /** Déplace un groupe d'un cran (delta = -1 vers le haut, +1 vers le bas) parmi les groupes actifs. */
    suspend fun moveGroup(id: Long, delta: Int) = db.withTransaction {
        val list = groups.all().filter { !it.archived }.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@withTransaction
        list.add(j, list.removeAt(i))
        val archived = groups.all().filter { it.archived }
        groups.updateAll((list + archived).mapIndexed { idx, g -> g.copy(position = idx) })
    }

    suspend fun deleteGroup(id: Long, moveTasksTo: Long?): GroupSnapshot? = db.withTransaction {
        val g = groups.byId(id) ?: return@withTransaction null
        val snap = GroupSnapshot(g, tasks.byGroup(id).map { snapshotOf(it) })
        if (moveTasksTo != null && moveTasksTo != id) {
            var pos = tasks.nextPosition(moveTasksTo)
            tasks.updateAll(tasks.byGroup(id).map { it.copy(groupId = moveTasksTo, position = pos++) })
        }
        groups.delete(g)
        snap
    }

    suspend fun restoreGroup(s: GroupSnapshot) = db.withTransaction {
        groups.insertAll(listOf(s.group))
        s.tasks.forEach { restoreTaskInternal(it) }
    }

    // ---------------------------------------------------------------- Tâches

    suspend fun createTask(
        groupId: Long,
        title: String,
        startDay: Long,
        endDay: Long,
        progress: Int = 0,
    ): Long = db.withTransaction {
        val p = progress.coerceIn(0, 100)
        val today = StatusRules.today()
        val id = tasks.insert(
            TaskEntity(
                groupId = groupId,
                title = title.trim(),
                startDay = minOf(startDay, endDay),
                endDay = maxOf(startDay, endDay),
                progress = p,
                completedDay = if (p >= 100) today else null,
                position = tasks.nextPosition(groupId),
            ),
        )
        events.insert(TaskEventEntity(taskId = id, day = today, kind = EventKind.CREATED))
        id
    }

    /**
     * Enregistre une tâche modifiée et trace dans l'historique les changements
     * significatifs d'avancement et de dates prévisionnelles.
     */
    suspend fun updateTask(updated: TaskEntity) = db.withTransaction {
        val old = tasks.byId(updated.id) ?: return@withTransaction
        val today = StatusRules.today()
        var t = updated.copy(
            progress = updated.progress.coerceIn(0, 100),
            startDay = minOf(updated.startDay, updated.endDay),
            endDay = maxOf(updated.startDay, updated.endDay),
            updatedAt = System.currentTimeMillis(),
        )
        // Date réelle d'achèvement : enregistrée au passage à 100 %, la fin prévue n'est pas modifiée.
        t = when {
            t.progress >= 100 && old.progress < 100 -> t.copy(completedDay = today)
            t.progress < 100 -> t.copy(completedDay = null)
            else -> t
        }
        tasks.update(t)
        if (old.progress != t.progress) logCoalesced(t.id, EventKind.PROGRESS, old.progress.toString(), t.progress.toString())
        if (old.startDay != t.startDay || old.endDay != t.endDay) {
            logCoalesced(t.id, EventKind.DATES, "${old.startDay}:${old.endDay}", "${t.startDay}:${t.endDay}")
        }
    }

    /** Regroupe les modifications successives rapprochées (curseur, glisser) en un seul événement. */
    private suspend fun logCoalesced(taskId: Long, kind: String, oldV: String, newV: String) {
        val now = System.currentTimeMillis()
        val last = events.lastOfKind(taskId, kind)
        if (last != null && now - last.timestamp < COALESCE_MS) {
            if (last.oldValue == newV) events.delete(last)
            else events.update(last.copy(newValue = newV, timestamp = now))
        } else {
            events.insert(TaskEventEntity(taskId = taskId, day = StatusRules.today(), timestamp = now, kind = kind, oldValue = oldV, newValue = newV))
        }
    }

    suspend fun setProgress(taskId: Long, progress: Int) {
        tasks.byId(taskId)?.let { updateTask(it.copy(progress = progress)) }
    }

    suspend fun duplicateTask(id: Long): Long? = db.withTransaction {
        val t = tasks.byId(id) ?: return@withTransaction null
        val newPos = t.position + 1
        tasks.updateAll(tasks.byGroup(t.groupId).filter { it.position >= newPos }.map { it.copy(position = it.position + 1) })
        val now = System.currentTimeMillis()
        tasks.insert(
            t.copy(
                id = 0, title = "${t.title} (copie)", progress = 0, completedDay = null,
                position = newPos, createdAt = now, updatedAt = now,
            ),
        )
    }

    suspend fun moveTaskToGroup(taskId: Long, groupId: Long) = db.withTransaction {
        val t = tasks.byId(taskId) ?: return@withTransaction
        if (t.groupId == groupId) return@withTransaction
        tasks.update(t.copy(groupId = groupId, position = tasks.nextPosition(groupId), updatedAt = System.currentTimeMillis()))
    }

    /** Réordonne une tâche dans son groupe (delta = -1 / +1). */
    suspend fun moveTask(taskId: Long, delta: Int) = db.withTransaction {
        val t = tasks.byId(taskId) ?: return@withTransaction
        val list = tasks.byGroup(t.groupId).toMutableList()
        val i = list.indexOfFirst { it.id == taskId }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@withTransaction
        list.add(j, list.removeAt(i))
        tasks.updateAll(list.mapIndexed { idx, x -> x.copy(position = idx) })
    }

    suspend fun setTaskArchived(id: Long, archived: Boolean) {
        tasks.byId(id)?.let { tasks.update(it.copy(archived = archived)) }
    }

    suspend fun deleteTask(id: Long): TaskSnapshot? = db.withTransaction {
        val t = tasks.byId(id) ?: return@withTransaction null
        val snap = snapshotOf(t)
        tasks.delete(t)
        snap
    }

    suspend fun restoreTask(s: TaskSnapshot) = db.withTransaction { restoreTaskInternal(s) }

    private suspend fun restoreTaskInternal(s: TaskSnapshot) {
        // Si le groupe d'origine n'existe plus, la tâche ne peut pas être restaurée sans lui.
        if (groups.byId(s.task.groupId) == null) return
        tasks.insertAll(listOf(s.task))
        annotations.insertAll(s.annotations)
        events.insertAll(s.events)
    }

    private suspend fun snapshotOf(t: TaskEntity) = TaskSnapshot(t, annotations.byTask(t.id), events.byTask(t.id))

    // ---------------------------------------------------------------- Annotations

    /** Ajoute un point d'avancement ; met à jour l'avancement de la tâche seulement si demandé. */
    suspend fun addAnnotation(a: AnnotationEntity): Long = db.withTransaction {
        val id = annotations.insert(a.copy(title = a.title.trim(), comment = a.comment.trim()))
        a.progress?.let { p -> tasks.byId(a.taskId)?.let { if (it.progress != p) updateTask(it.copy(progress = p)) } }
        id
    }

    suspend fun updateAnnotation(a: AnnotationEntity) = db.withTransaction {
        annotations.update(a.copy(title = a.title.trim(), comment = a.comment.trim()))
        a.progress?.let { p -> tasks.byId(a.taskId)?.let { if (it.progress != p) updateTask(it.copy(progress = p)) } }
    }

    suspend fun deleteAnnotation(a: AnnotationEntity) = annotations.delete(a)

    suspend fun restoreAnnotation(a: AnnotationEntity) = annotations.insertAll(listOf(a))

    // ---------------------------------------------------------------- Sauvegarde

    suspend fun exportAll(): FullData = db.withTransaction {
        FullData(groups.all(), tasks.all(), annotations.all(), events.all())
    }

    /** Remplace intégralement les données (restauration). Atomique : tout ou rien. */
    suspend fun replaceAll(data: FullData) = db.withTransaction {
        events.deleteAll(); annotations.deleteAll(); tasks.deleteAll(); groups.deleteAll()
        groups.insertAll(data.groups)
        tasks.insertAll(data.tasks)
        annotations.insertAll(data.annotations)
        events.insertAll(data.events)
    }

    suspend fun taskCount(): Int = tasks.count()

    /** Utilitaire d'importation : exécute un bloc dans une transaction unique. */
    suspend fun <T> transaction(block: suspend () -> T): T = db.withTransaction { block() }

    internal suspend fun logEvent(e: TaskEventEntity) = events.insert(e)

    internal val groupDao get() = groups
    internal val taskDao get() = tasks

    companion object {
        const val COALESCE_MS = 10 * 60 * 1000L
    }
}
