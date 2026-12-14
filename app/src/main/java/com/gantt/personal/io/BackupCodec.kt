package com.gantt.personal.io

import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.data.db.GroupEntity
import com.gantt.personal.data.db.TaskEntity
import com.gantt.personal.data.db.TaskEventEntity
import com.gantt.personal.data.repo.FullData
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Format de sauvegarde JSON, versionné et indépendant du schéma de la base. */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    @SerialName("format_version") val formatVersion: Int = CURRENT_VERSION,
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("exported_at") val exportedAt: Long = System.currentTimeMillis(),
    val groups: List<BGroup> = emptyList(),
    val tasks: List<BTask> = emptyList(),
    val annotations: List<BAnnotation> = emptyList(),
    val events: List<BEvent> = emptyList(),
) {
    companion object {
        const val FORMAT = "gantt-backup"
        const val CURRENT_VERSION = 1
    }
}

/** Dates au format ISO (aaaa-mm-jj) : lisibles et sans ambiguïté de fuseau. */
@Serializable
data class BGroup(
    val id: Long, val name: String, val color: Long, val position: Int,
    val collapsed: Boolean = false, val archived: Boolean = false,
    @SerialName("created_at") val createdAt: Long = 0,
)

@Serializable
data class BTask(
    val id: Long, @SerialName("group_id") val groupId: Long, val title: String,
    val start: String, val end: String, val progress: Int = 0, val notes: String = "",
    val priority: Int = 0, val color: Long? = null, val blocked: Boolean = false,
    @SerialName("blocked_reason") val blockedReason: String = "",
    @SerialName("completed") val completed: String? = null,
    val reminder: String? = null,
    val position: Int = 0, val archived: Boolean = false,
    @SerialName("created_at") val createdAt: Long = 0, @SerialName("updated_at") val updatedAt: Long = 0,
)

@Serializable
data class BAnnotation(
    val id: Long, @SerialName("task_id") val taskId: Long, val date: String, val title: String,
    val comment: String = "", val type: String? = null, val progress: Int? = null,
    @SerialName("created_at") val createdAt: Long = 0,
)

@Serializable
data class BEvent(
    val id: Long, @SerialName("task_id") val taskId: Long, val date: String, val timestamp: Long,
    val kind: String, @SerialName("old") val oldValue: String = "", @SerialName("new") val newValue: String = "",
)

class BackupFormatException(message: String) : Exception(message)

object BackupCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private fun d(day: Long) = java.time.LocalDate.ofEpochDay(day).toString()
    private fun p(s: String) = java.time.LocalDate.parse(s).toEpochDay()

    fun encode(data: FullData, appVersion: String): String = json.encodeToString(
        BackupFile.serializer(),
        BackupFile(
            appVersion = appVersion,
            groups = data.groups.map { BGroup(it.id, it.name, it.color, it.position, it.collapsed, it.archived, it.createdAt) },
            tasks = data.tasks.map {
                BTask(
                    it.id, it.groupId, it.title, d(it.startDay), d(it.endDay), it.progress, it.notes, it.priority, it.color,
                    it.blocked, it.blockedReason, it.completedDay?.let(::d), it.reminderDay?.let(::d), it.position, it.archived,
                    it.createdAt, it.updatedAt,
                )
            },
            annotations = data.annotations.map { BAnnotation(it.id, it.taskId, d(it.day), it.title, it.comment, it.type, it.progress, it.createdAt) },
            events = data.events.map { BEvent(it.id, it.taskId, d(it.day), it.timestamp, it.kind, it.oldValue, it.newValue) },
        ),
    )

    /** Décode et valide une sauvegarde. Lève [BackupFormatException] avec un message clair en cas de problème. */
    fun decode(text: String): FullData {
        val file = try {
            val root = json.parseToJsonElement(text)
            val format = (root as? kotlinx.serialization.json.JsonObject)?.get("format")
            if (format == null || format.toString().trim('"') != BackupFile.FORMAT) {
                throw BackupFormatException("Ce fichier n'est pas une sauvegarde Gantt.")
            }
            json.decodeFromJsonElement(BackupFile.serializer(), root)
        } catch (e: BackupFormatException) {
            throw e
        } catch (e: Exception) {
            throw BackupFormatException("Ce fichier n'est pas une sauvegarde Gantt lisible.")
        }
        if (file.format != BackupFile.FORMAT) throw BackupFormatException("Ce fichier n'est pas une sauvegarde Gantt.")
        if (file.formatVersion > BackupFile.CURRENT_VERSION) {
            throw BackupFormatException("Sauvegarde créée par une version plus récente de Gantt. Mettez l'application à jour.")
        }
        return try {
            val groups = file.groups.map { GroupEntity(it.id, it.name, it.color, it.position, it.collapsed, it.archived, it.createdAt) }
            val groupIds = groups.map { it.id }.toSet()
            val tasks = file.tasks.map {
                if (it.groupId !in groupIds) throw BackupFormatException("Sauvegarde incohérente : tâche « ${it.title} » sans groupe.")
                TaskEntity(
                    id = it.id, groupId = it.groupId, title = it.title, startDay = p(it.start), endDay = p(it.end),
                    progress = it.progress.coerceIn(0, 100), notes = it.notes, priority = it.priority, color = it.color,
                    blocked = it.blocked, blockedReason = it.blockedReason, completedDay = it.completed?.let(::p),
                    reminderDay = it.reminder?.let(::p), position = it.position, archived = it.archived,
                    createdAt = it.createdAt, updatedAt = it.updatedAt,
                )
            }
            val taskIds = tasks.map { it.id }.toSet()
            val annotations = file.annotations.filter { it.taskId in taskIds }.map {
                AnnotationEntity(it.id, it.taskId, p(it.date), it.title, it.comment, it.type, it.progress, it.createdAt)
            }
            val events = file.events.filter { it.taskId in taskIds }.map {
                TaskEventEntity(it.id, it.taskId, p(it.date), it.timestamp, it.kind, it.oldValue, it.newValue)
            }
            FullData(groups, tasks, annotations, events)
        } catch (e: BackupFormatException) {
            throw e
        } catch (e: Exception) {
            throw BackupFormatException("Sauvegarde endommagée : ${e.message ?: "données invalides"}.")
        }
    }
}
