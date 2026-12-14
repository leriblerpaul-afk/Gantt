package com.gantt.personal.io

import com.gantt.personal.data.db.EventKind
import com.gantt.personal.data.db.GroupEntity
import com.gantt.personal.data.db.TaskEntity
import com.gantt.personal.data.db.TaskEventEntity
import com.gantt.personal.data.repo.PlanningRepository
import com.gantt.personal.domain.GroupPalette
import com.gantt.personal.domain.StatusRules

/** Tâche prête à être importée (dates validées / corrigées par l'utilisateur). */
data class ResolvedTask(val title: String, val progress: Int, val startDay: Long, val endDay: Long)
data class ResolvedGroup(val name: String, val tasks: List<ResolvedTask>)

data class ImportResult(val groupsCreated: Int, val tasksCreated: Int, val tasksUpdated: Int, val tasksUnchanged: Int)

/**
 * Applique une importation sans créer de doublons : les groupes et les tâches existants sont
 * reconnus par leur intitulé (casse, accents et espaces ignorés). Une tâche existante est mise à
 * jour (dates, avancement) si [updateExisting], sinon laissée telle quelle ; ses annotations sont
 * toujours conservées.
 */
class ImportApplier(private val repo: PlanningRepository) {

    suspend fun apply(groups: List<ResolvedGroup>, updateExisting: Boolean): ImportResult = repo.transaction {
        val gDao = repo.groupDao
        val tDao = repo.taskDao
        var gCreated = 0; var tCreated = 0; var tUpdated = 0; var tSame = 0
        val today = StatusRules.today()
        val existingGroups = gDao.all().associateBy { ExcelPlanningParser.key(it.name) }.toMutableMap()

        for (g in groups) {
            val key = ExcelPlanningParser.key(g.name)
            val group = existingGroups[key] ?: run {
                val pos = gDao.nextPosition()
                val id = gDao.insert(GroupEntity(name = g.name.trim(), color = GroupPalette.forIndex(pos), position = pos))
                gCreated++
                GroupEntity(id = id, name = g.name, color = GroupPalette.forIndex(pos), position = pos).also { existingGroups[key] = it }
            }
            val existingTasks = tDao.byGroup(group.id).associateBy { ExcelPlanningParser.key(it.title) }.toMutableMap()
            for (t in g.tasks) {
                val tk = ExcelPlanningParser.key(t.title)
                val found = existingTasks[tk]
                if (found == null) {
                    val p = t.progress.coerceIn(0, 100)
                    val id = tDao.insert(
                        TaskEntity(
                            groupId = group.id, title = t.title.trim(), startDay = minOf(t.startDay, t.endDay),
                            endDay = maxOf(t.startDay, t.endDay), progress = p, completedDay = if (p >= 100) today else null,
                            position = tDao.nextPosition(group.id),
                        ),
                    )
                    repo.logEvent(TaskEventEntity(taskId = id, day = today, kind = EventKind.CREATED, newValue = "import"))
                    existingTasks[tk] = tDao.byId(id)!!
                    tCreated++
                } else if (updateExisting &&
                    (found.startDay != t.startDay || found.endDay != t.endDay || found.progress != t.progress)
                ) {
                    repo.updateTask(found.copy(startDay = t.startDay, endDay = t.endDay, progress = t.progress))
                    tUpdated++
                } else {
                    tSame++
                }
            }
        }
        ImportResult(gCreated, tCreated, tUpdated, tSame)
    }
}
