package com.gantt.personal.io

import com.gantt.personal.data.db.EventKind
import com.gantt.personal.data.repo.FullData
import com.gantt.personal.domain.AnnotationType
import com.gantt.personal.domain.Priority
import com.gantt.personal.domain.StatusRules
import java.io.OutputStream

/** Export structuré du planning en XLSX (groupes, tâches, annotations, historique). */
object PlanningXlsx {
    const val SHEET_TASKS = "Tâches"
    val TASK_HEADER = listOf(
        "Groupe", "Tâche", "Avancement", "Début", "Fin", "Durée (jours)", "Statut", "En attente",
        "Motif d'attente", "Priorité", "Achevée le", "Archivée", "Notes", "Annotations",
    )

    fun write(data: FullData, out: OutputStream, today: Long = StatusRules.today()) {
        val groupsById = data.groups.associateBy { it.id }
        val groupOrder = data.groups.sortedBy { it.position }.mapIndexed { i, g -> g.id to i }.toMap()
        val tasksSorted = data.tasks.sortedWith(compareBy({ groupOrder[it.groupId] ?: Int.MAX_VALUE }, { it.position }))
        val tasksById = data.tasks.associateBy { it.id }
        val annCount = data.annotations.groupingBy { it.taskId }.eachCount()

        val groupsSheet = XSheet(
            "Groupes", listOf("Ordre", "Groupe", "Couleur", "Archivé", "Tâches", "Avancement moyen"),
            data.groups.sortedBy { it.position }.mapIndexed { i, g ->
                val ts = data.tasks.filter { it.groupId == g.id }
                listOf(
                    XCell.Num((i + 1).toDouble()), XCell.Text(g.name), XCell.Text("#%06X".format(g.color and 0xFFFFFF)),
                    XCell.Text(if (g.archived) "Oui" else "Non"), XCell.Num(ts.size.toDouble()),
                    if (ts.isEmpty()) XCell.Empty else XCell.Percent(ts.sumOf { it.progress } / 100.0 / ts.size),
                )
            },
            listOf(8.0, 42.0, 10.0, 10.0, 8.0, 18.0),
        )

        val tasksSheet = XSheet(
            SHEET_TASKS, TASK_HEADER,
            tasksSorted.map { t ->
                val st = StatusRules.timeStatus(t.startDay, t.endDay, t.progress, today)
                listOf(
                    XCell.Text(groupsById[t.groupId]?.name.orEmpty()), XCell.Text(t.title), XCell.Percent(t.progress / 100.0),
                    XCell.Date(t.startDay), XCell.Date(t.endDay), XCell.Num(StatusRules.durationDays(t.startDay, t.endDay).toDouble()),
                    XCell.Text(st.label), XCell.Text(if (t.blocked) "Oui" else "Non"), XCell.Text(t.blockedReason),
                    XCell.Text(Priority.of(t.priority).let { if (it == Priority.NONE) "" else it.label }),
                    t.completedDay?.let { XCell.Date(it) } ?: XCell.Empty, XCell.Text(if (t.archived) "Oui" else "Non"),
                    XCell.Text(t.notes), XCell.Num((annCount[t.id] ?: 0).toDouble()),
                )
            },
            listOf(32.0, 48.0, 12.0, 12.0, 12.0, 12.0, 12.0, 11.0, 24.0, 10.0, 12.0, 10.0, 40.0, 12.0),
        )

        val annSheet = XSheet(
            "Annotations", listOf("Groupe", "Tâche", "Date", "Type", "Titre", "Commentaire", "Avancement enregistré"),
            data.annotations.sortedWith(compareBy({ it.day }, { it.createdAt })).map { a ->
                val t = tasksById[a.taskId]
                listOf(
                    XCell.Text(t?.let { groupsById[it.groupId]?.name }.orEmpty()), XCell.Text(t?.title.orEmpty()), XCell.Date(a.day),
                    XCell.Text(AnnotationType.fromCode(a.type)?.label.orEmpty()), XCell.Text(a.title), XCell.Text(a.comment),
                    a.progress?.let { XCell.Percent(it / 100.0) } ?: XCell.Empty,
                )
            },
            listOf(32.0, 40.0, 12.0, 20.0, 40.0, 60.0, 14.0),
        )

        val histSheet = XSheet(
            "Historique", listOf("Groupe", "Tâche", "Date", "Changement", "Avant", "Après"),
            data.events.filter { it.kind != EventKind.CREATED }.sortedBy { it.timestamp }.map { e ->
                val t = tasksById[e.taskId]
                val (label, before, after) = when (e.kind) {
                    EventKind.PROGRESS -> Triple("Avancement", "${e.oldValue} %", "${e.newValue} %")
                    EventKind.DATES -> Triple("Dates prévisionnelles", rangeText(e.oldValue), rangeText(e.newValue))
                    else -> Triple(e.kind, e.oldValue, e.newValue)
                }
                listOf(
                    XCell.Text(t?.let { groupsById[it.groupId]?.name }.orEmpty()), XCell.Text(t?.title.orEmpty()),
                    XCell.Date(e.day), XCell.Text(label), XCell.Text(before), XCell.Text(after),
                )
            },
            listOf(32.0, 40.0, 12.0, 22.0, 26.0, 26.0),
        )
        XlsxWriter.write(listOf(tasksSheet, groupsSheet, annSheet, histSheet), out)
    }

    private fun rangeText(v: String): String {
        val parts = v.split(":").mapNotNull { it.toLongOrNull() }
        return if (parts.size == 2) "${ExcelPlanningParser.formatDay(parts[0])} → ${ExcelPlanningParser.formatDay(parts[1])}" else v
    }

    /** Relit un export Gantt (feuille « Tâches ») pour permettre sa réimportation. */
    fun parseExport(wb: XlsxWorkbook): ImportPreview? {
        val sheet = wb.sheetLike(SHEET_TASKS) ?: return null
        val header = sheet.row(1).mapValues { it.value.text.trim() }
        if (header[1] != "Groupe" || header[2] != "Tâche") return null
        val groups = LinkedHashMap<String, MutableList<ImportedTask>>()
        val firstRow = HashMap<String, Int>()
        for (r in sheet.rowNumbers.filter { it > 1 }) {
            val g = sheet.cell(r, 1)?.text?.trim().orEmpty()
            val title = sheet.cell(r, 2)?.text?.trim().orEmpty()
            if (title.isEmpty()) continue
            val gName = g.ifEmpty { "Sans groupe" }
            val (p, pw) = ExcelPlanningParser.parseProgress(sheet.cell(r, 3))
            var start = ExcelPlanningParser.parseDate(sheet.cell(r, 4), wb.date1904, "début")
            var end = ExcelPlanningParser.parseDate(sheet.cell(r, 5), wb.date1904, "fin")
            if (start.day != null && end.day != null && end.day!! < start.day!!) end = end.copy(error = "La fin est antérieure au début.")
            firstRow.putIfAbsent(gName, r)
            groups.getOrPut(gName) { ArrayList() } += ImportedTask(r, title, p, start, end, pw)
        }
        return ImportPreview(sheet.name, groups.map { (n, ts) -> ImportedGroup(firstRow[n] ?: 0, n, ts) }, emptyList())
    }
}
