package com.gantt.personal.gantt

import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.data.db.GroupEntity
import com.gantt.personal.data.db.TaskEntity

/** Ligne affichée dans le diagramme (et dans la colonne des intitulés, parfaitement alignée). */
sealed interface GanttRow {
    val top: Float
    val height: Float
    val key: Long

    data class Group(
        override val top: Float,
        override val height: Float,
        val group: GroupEntity,
        val taskCount: Int,
        val doneCount: Int,
        /** Avancement global : moyenne des avancements des tâches. */
        val avgProgress: Int,
        val spanStart: Long?,
        val spanEnd: Long?,
        /** 0 = replié, 1 = déplié (valeur animée). */
        val expansion: Float,
    ) : GanttRow {
        override val key: Long get() = -group.id
    }

    data class Task(
        override val top: Float,
        override val height: Float,
        val task: TaskEntity,
        val color: Long,
        val annotations: List<AnnotationEntity>,
        /** Opacité (repli animé du groupe). */
        val alpha: Float,
    ) : GanttRow {
        override val key: Long get() = task.id
    }
}

data class GanttLayoutResult(val rows: List<GanttRow>, val contentHeight: Float) {
    /** Ligne située à l'ordonnée [y] (coordonnées du contenu), par recherche dichotomique. */
    fun rowAt(y: Float): GanttRow? {
        var lo = 0
        var hi = rows.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val r = rows[mid]
            when {
                y < r.top -> hi = mid - 1
                y >= r.top + r.height -> lo = mid + 1
                else -> return r
            }
        }
        return null
    }

    /** Indice de la première ligne visible à partir de [y]. */
    fun firstIndexFrom(y: Float): Int {
        var lo = 0
        var hi = rows.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (rows[mid].top + rows[mid].height <= y) lo = mid + 1 else hi = mid
        }
        return lo
    }
}

object GanttLayout {
    /**
     * Construit les lignes à partir des groupes (ordonnés) et de leurs tâches visibles.
     * [expansion] donne l'état animé de chaque groupe (1 = déplié).
     */
    fun build(
        groups: List<GroupEntity>,
        tasksByGroup: Map<Long, List<TaskEntity>>,
        allTasksByGroup: Map<Long, List<TaskEntity>>,
        annotationsByTask: Map<Long, List<AnnotationEntity>>,
        expansion: (GroupEntity) -> Float,
        groupHeight: Float,
        taskHeight: Float,
    ): GanttLayoutResult {
        val rows = ArrayList<GanttRow>(groups.size + tasksByGroup.values.sumOf { it.size })
        var y = 0f
        for (g in groups) {
            val all = allTasksByGroup[g.id].orEmpty()
            val visible = tasksByGroup[g.id].orEmpty()
            val e = expansion(g).coerceIn(0f, 1f)
            rows += GanttRow.Group(
                top = y, height = groupHeight, group = g,
                taskCount = all.size, doneCount = all.count { it.progress >= 100 },
                avgProgress = if (all.isEmpty()) 0 else Math.round(all.sumOf { it.progress }.toFloat() / all.size),
                spanStart = all.minOfOrNull { it.startDay }, spanEnd = all.maxOfOrNull { it.endDay },
                expansion = e,
            )
            y += groupHeight
            if (e > 0.001f) {
                for (t in visible) {
                    val h = taskHeight * e
                    rows += GanttRow.Task(y, h, t, t.color ?: g.color, annotationsByTask[t.id].orEmpty(), e)
                    y += h
                }
            }
        }
        return GanttLayoutResult(rows, y)
    }
}

/** Regroupement des marqueurs d'annotations trop proches pour être distingués. */
object MarkerClustering {
    data class Cluster(val x: Float, val items: List<AnnotationEntity>)

    /** [xOf] donne l'abscisse écran d'une annotation ; [minDistance] en pixels. */
    fun cluster(annotations: List<AnnotationEntity>, xOf: (AnnotationEntity) -> Float, minDistance: Float): List<Cluster> {
        if (annotations.isEmpty()) return emptyList()
        val sorted = annotations.sortedWith(compareBy({ it.day }, { it.createdAt }))
        val out = ArrayList<Cluster>()
        var bucket = ArrayList<AnnotationEntity>()
        var bucketStartX = 0f
        var sumX = 0f
        for (a in sorted) {
            val x = xOf(a)
            if (bucket.isEmpty() || x - bucketStartX <= minDistance) {
                if (bucket.isEmpty()) bucketStartX = x
                bucket += a; sumX += x
            } else {
                out += Cluster(sumX / bucket.size, bucket)
                bucket = arrayListOf(a); bucketStartX = x; sumX = x
            }
        }
        if (bucket.isNotEmpty()) out += Cluster(sumX / bucket.size, bucket)
        return out
    }
}
