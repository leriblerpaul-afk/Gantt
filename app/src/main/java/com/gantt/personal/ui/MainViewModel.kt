package com.gantt.personal.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gantt.personal.GanttApp
import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.data.db.GroupEntity
import com.gantt.personal.data.db.TaskEntity
import com.gantt.personal.data.prefs.Settings
import com.gantt.personal.data.prefs.TaskFilter
import com.gantt.personal.data.prefs.ThemeMode
import com.gantt.personal.data.repo.Planning
import com.gantt.personal.domain.StatusRules
import com.gantt.personal.domain.TimeStatus
import com.gantt.personal.gantt.GanttViewport
import com.gantt.personal.gantt.Scale
import com.gantt.personal.io.BackupInfo
import com.gantt.personal.io.ExcelPlanningParser
import com.gantt.personal.io.ImportPreview
import com.gantt.personal.io.ResolvedGroup
import com.gantt.personal.notifications.Reminders
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Normalizer

enum class Tab(val label: String) { PLANNING("Planning"), TASKS("Tâches"), SETTINGS("Paramètres") }

sealed interface Overlay {
    data object Activity : Overlay
    data object Archives : Overlay
    data object Backups : Overlay
    data class Import(val preview: ImportPreview) : Overlay
}

/** Message éphémère (Snackbar), avec action facultative (ex. « Annuler »). */
data class UiMessage(val text: String, val actionLabel: String? = null, val action: (suspend () -> Unit)? = null)

/** Cible de l'éditeur d'annotation : nouvelle annotation (id = null) ou modification. */
data class AnnotationTarget(val taskId: Long, val annotation: AnnotationEntity?)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val c = (app as GanttApp).container
    val repo = c.repository
    private val settingsRepo = c.settings
    val backups = c.backups

    val planning: StateFlow<Planning> = repo.planning.stateIn(viewModelScope, SharingStarted.Eagerly, Planning())
    val settings: StateFlow<Settings?> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Vue du diagramme : conservée pendant les rotations et les modifications. */
    val viewport = GanttViewport(Scale.MONTHS.pxPerDayDp)
    var viewportInitialized = false

    // ---------------------------------------------------------------- État d'interface
    var tab by mutableStateOf(Tab.PLANNING)
    var overlay by mutableStateOf<Overlay?>(null)
    var openTaskId by mutableStateOf<Long?>(null)
    var annotationTarget by mutableStateOf<AnnotationTarget?>(null)
    var fullscreen by mutableStateOf(false)
    var editMode by mutableStateOf(false)
    var query by mutableStateOf("")
    var busy by mutableStateOf<String?>(null)

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    init {
        viewModelScope.launch { runCatching { backups.dailyBackupIfNeeded() } }
        viewModelScope.launch {
            val s = settingsRepo.current()
            if (s.pxPerDayDp > 0f) viewport.ppdDp = s.pxPerDayDp
        }
    }

    fun message(text: String, actionLabel: String? = null, action: (suspend () -> Unit)? = null) {
        _messages.tryEmit(UiMessage(text, actionLabel, action))
    }

    private fun launchSafe(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: Exception) {
            message("Erreur : ${e.message ?: e.javaClass.simpleName}")
        }
    }

    // ---------------------------------------------------------------- Filtres

    /** Tâches visibles dans le diagramme : non archivées, terminées masquées si demandé. */
    fun ganttTasksByGroup(p: Planning, s: Settings?): Map<Long, List<TaskEntity>> =
        p.tasks.asSequence()
            .filter { !it.archived && (s?.hideCompleted != true || it.progress < 100) }
            .filter { s == null || s.groupFilter == 0L || it.groupId == s.groupFilter }
            .groupBy { it.groupId }

    fun ganttGroups(p: Planning, s: Settings?): List<GroupEntity> =
        p.groups.filter { !it.archived && (s == null || s.groupFilter == 0L || it.id == s.groupFilter) }

    fun matchesFilter(t: TaskEntity, f: TaskFilter, today: Long): Boolean {
        val st = StatusRules.timeStatus(t.startDay, t.endDay, t.progress, today)
        return when (f) {
            TaskFilter.ALL -> true
            TaskFilter.IN_PROGRESS -> st == TimeStatus.IN_PROGRESS
            TaskFilter.UPCOMING -> st == TimeStatus.UPCOMING
            TaskFilter.DONE -> st == TimeStatus.DONE
            TaskFilter.LATE -> st == TimeStatus.LATE
            TaskFilter.WAITING -> t.blocked
        }
    }

    fun fold(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    // ---------------------------------------------------------------- Réglages

    fun setTheme(v: ThemeMode) = launchSafe { settingsRepo.setTheme(v) }
    fun setHideCompleted(v: Boolean) = launchSafe { settingsRepo.setHideCompleted(v) }
    fun setFilter(v: TaskFilter) = launchSafe { settingsRepo.setFilter(v) }
    fun setGroupFilter(v: Long) = launchSafe { settingsRepo.setGroupFilter(v) }
    fun setSummaryExpanded(v: Boolean) = launchSafe { settingsRepo.setSummaryExpanded(v) }
    fun persistZoom() = launchSafe { settingsRepo.setPxPerDay(viewport.ppdDp) }

    fun setRemindersEnabled(v: Boolean) = launchSafe {
        settingsRepo.setRemindersEnabled(v)
        Reminders.reschedule(getApplication(), settingsRepo.current())
    }

    fun setReminderDays(v: Int) = launchSafe {
        settingsRepo.setReminderDaysBefore(v)
        Reminders.reschedule(getApplication(), settingsRepo.current())
    }

    fun setWeeklyReminder(v: Boolean) = launchSafe {
        settingsRepo.setWeeklyReminder(v)
        Reminders.reschedule(getApplication(), settingsRepo.current())
    }

    // ---------------------------------------------------------------- Groupes

    fun createGroup(name: String, color: Long?) = launchSafe {
        if (name.isNotBlank()) repo.createGroup(name, color)
    }

    fun updateGroup(g: GroupEntity) = launchSafe { repo.updateGroup(g) }
    fun toggleGroup(id: Long) = launchSafe {
        planning.value.groupById[id]?.let { repo.setCollapsed(id, !it.collapsed) }
    }
    fun setAllCollapsed(collapsed: Boolean) = launchSafe { repo.setAllCollapsed(collapsed) }
    fun moveGroup(id: Long, delta: Int) = launchSafe { repo.moveGroup(id, delta) }

    fun archiveGroup(id: Long, archived: Boolean) = launchSafe {
        repo.setGroupArchived(id, archived)
        if (archived) message("Groupe archivé", "Annuler") { repo.setGroupArchived(id, false) }
    }

    fun deleteGroup(id: Long, moveTasksTo: Long?) = launchSafe {
        backups.safetyBackup("avant-suppression")
        val snap = repo.deleteGroup(id, moveTasksTo) ?: return@launchSafe
        message("Groupe « ${snap.group.name} » supprimé", "Annuler") { repo.restoreGroup(snap) }
    }

    // ---------------------------------------------------------------- Tâches

    fun createTask(groupId: Long, title: String, start: Long, end: Long, onCreated: (Long) -> Unit = {}) = launchSafe {
        if (title.isBlank()) return@launchSafe
        val id = repo.createTask(groupId, title, start, end)
        onCreated(id)
    }

    fun updateTask(t: TaskEntity) = launchSafe { repo.updateTask(t) }

    fun setProgress(taskId: Long, p: Int) = launchSafe { repo.setProgress(taskId, p) }

    fun completeTask(taskId: Long) = launchSafe {
        val before = planning.value.taskById[taskId]?.progress ?: return@launchSafe
        repo.setProgress(taskId, 100)
        message("Tâche terminée", "Annuler") { repo.setProgress(taskId, before) }
    }

    fun setTaskDates(taskId: Long, start: Long, end: Long) = launchSafe {
        planning.value.taskById[taskId]?.let { old ->
            repo.updateTask(old.copy(startDay = start, endDay = end))
            message("Dates modifiées", "Annuler") {
                repo.taskDao.byId(taskId)?.let { repo.updateTask(it.copy(startDay = old.startDay, endDay = old.endDay)) }
            }
        }
    }

    fun duplicateTask(id: Long) = launchSafe {
        repo.duplicateTask(id)?.let { newId -> message("Tâche dupliquée", "Ouvrir") { openTaskId = newId } }
    }

    fun moveTaskToGroup(taskId: Long, groupId: Long) = launchSafe {
        val old = planning.value.taskById[taskId]?.groupId ?: return@launchSafe
        repo.moveTaskToGroup(taskId, groupId)
        val name = planning.value.groupById[groupId]?.name.orEmpty()
        message("Déplacée vers « $name »", "Annuler") { repo.moveTaskToGroup(taskId, old) }
    }

    fun moveTask(taskId: Long, delta: Int) = launchSafe { repo.moveTask(taskId, delta) }

    fun archiveTask(id: Long, archived: Boolean) = launchSafe {
        repo.setTaskArchived(id, archived)
        if (archived) {
            if (openTaskId == id) openTaskId = null
            message("Tâche archivée", "Annuler") { repo.setTaskArchived(id, false) }
        }
    }

    fun deleteTask(id: Long) = launchSafe {
        if (openTaskId == id) openTaskId = null
        val snap = repo.deleteTask(id) ?: return@launchSafe
        message("Tâche supprimée", "Annuler") { repo.restoreTask(snap) }
    }

    // ---------------------------------------------------------------- Annotations

    fun saveAnnotation(a: AnnotationEntity) = launchSafe {
        if (a.id == 0L) repo.addAnnotation(a) else repo.updateAnnotation(a)
        message(if (a.id == 0L) "Point d'avancement ajouté" else "Point d'avancement modifié")
    }

    fun deleteAnnotation(a: AnnotationEntity) = launchSafe {
        repo.deleteAnnotation(a)
        message("Point d'avancement supprimé", "Annuler") { repo.restoreAnnotation(a) }
    }

    // ---------------------------------------------------------------- Import / export

    fun openXlsxImport(uri: Uri) = launchSafe {
        busy = "Lecture du fichier…"
        try {
            val bytes = backups.readUri(uri)
            val preview = backups.readXlsxPreview(bytes)
            if (preview.taskCount == 0) message("Aucune tâche trouvée dans ce fichier.") else overlay = Overlay.Import(preview)
        } finally {
            busy = null
        }
    }

    fun applyImport(groups: List<ResolvedGroup>, updateExisting: Boolean) = launchSafe {
        busy = "Importation…"
        try {
            backups.safetyBackup("avant-import")
            val r = c.importer.apply(groups, updateExisting)
            overlay = null
            tab = Tab.PLANNING
            message("Import terminé : ${r.tasksCreated} tâche(s) créée(s), ${r.tasksUpdated} mise(s) à jour, ${r.groupsCreated} groupe(s) créé(s).")
            fitAllRequested = true
        } finally {
            busy = null
        }
    }

    /** Demande au planning d'afficher l'ensemble (après un import). */
    var fitAllRequested by mutableStateOf(false)

    fun exportJson(uri: Uri) = launchSafe {
        busy = "Exportation…"
        try {
            val bytes = backups.buildJson()
            val check = backups.verifyJson(bytes)
            backups.writeToUri(uri, bytes)
            message("Sauvegarde exportée et vérifiée : ${check.groups} groupes, ${check.tasks} tâches, ${check.annotations} annotations.")
        } finally {
            busy = null
        }
    }

    fun exportXlsx(uri: Uri) = launchSafe {
        busy = "Exportation…"
        try {
            val bytes = backups.buildXlsx()
            val check = backups.verifyXlsx(bytes)
            backups.writeToUri(uri, bytes)
            message("Fichier Excel exporté et vérifié : ${check.tasks} tâches, ${check.annotations} annotations.")
        } finally {
            busy = null
        }
    }

    suspend fun shareJson(): Uri {
        val bytes = backups.buildJson()
        backups.verifyJson(bytes)
        return backups.shareable(backups.suggestedName("json"), bytes)
    }

    fun restoreFromUri(uri: Uri) = launchSafe {
        busy = "Restauration…"
        try {
            val data = backups.decodeBackup(backups.readUri(uri))
            backups.restore(data)
            message("Sauvegarde restaurée : ${data.groups.size} groupes, ${data.tasks.size} tâches. L'état précédent a été sauvegardé.")
            fitAllRequested = true
        } finally {
            busy = null
        }
    }

    fun restoreLocal(info: BackupInfo) = launchSafe {
        busy = "Restauration…"
        try {
            backups.restoreLocal(info)
            message("Sauvegarde du ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(info.timestamp))} restaurée.")
            overlay = null
            fitAllRequested = true
        } finally {
            busy = null
        }
    }

    fun importKey(s: String) = ExcelPlanningParser.key(s)
}
