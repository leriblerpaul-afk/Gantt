package com.gantt.personal

import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.data.db.GroupEntity
import com.gantt.personal.data.db.TaskEntity
import com.gantt.personal.gantt.AxisUnit
import com.gantt.personal.gantt.GanttLayout
import com.gantt.personal.gantt.GanttRow
import com.gantt.personal.gantt.MarkerClustering
import com.gantt.personal.gantt.Scale
import com.gantt.personal.gantt.TimeAxis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GanttEngineTest {
    private fun d(s: String) = LocalDate.parse(s).toEpochDay()

    @Test fun scaleNearest() {
        Scale.entries.forEach { assertEquals(it, Scale.nearest(it.pxPerDayDp)) }
        assertEquals(Scale.YEARS, Scale.nearest(0.1f))
        assertEquals(Scale.DAYS, Scale.nearest(140f))
    }

    @Test fun headerAdaptsToZoom() {
        assertEquals(AxisUnit.DAY, TimeAxis.headerFor(44f).bottom)
        assertEquals(AxisUnit.WEEK, TimeAxis.headerFor(13f).bottom)
        assertEquals(AxisUnit.MONTH, TimeAxis.headerFor(3.6f).bottom)
        assertEquals(AxisUnit.QUARTER, TimeAxis.headerFor(1.25f).bottom)
        assertEquals(AxisUnit.YEAR, TimeAxis.headerFor(0.42f).bottom)
    }

    @Test fun ticksAreContiguousAndAligned() {
        for (u in AxisUnit.entries) {
            val ticks = TimeAxis.ticks(u, d("2026-01-15"), d("2029-06-30"), 5f)
            for (i in 1 until ticks.size) assertEquals(ticks[i - 1].endDay, ticks[i].startDay)
            assertTrue(ticks.first().startDay <= d("2026-01-15"))
        }
        val weeks = TimeAxis.ticks(AxisUnit.WEEK, d("2026-12-14"), d("2027-01-31"), 13f)
        weeks.forEach { assertEquals(java.time.DayOfWeek.MONDAY, LocalDate.ofEpochDay(it.startDay).dayOfWeek) }
        val months = TimeAxis.ticks(AxisUnit.MONTH, d("2026-12-14"), d("2027-03-01"), 4f)
        assertEquals(listOf(d("2026-12-01"), d("2027-01-01"), d("2027-02-01"), d("2027-03-01")), months.map { it.startDay })
    }

    @Test fun frenchLabels() {
        assertEquals("Décembre 2026", TimeAxis.label(AxisUnit.MONTH, d("2026-12-01"), 200f))
        assertEquals("T1 2027", TimeAxis.label(AxisUnit.QUARTER, d("2027-01-01"), 100f))
    }

    private fun bigPlanning(groups: Int, tasksPer: Int): Triple<List<GroupEntity>, Map<Long, List<TaskEntity>>, Map<Long, List<AnnotationEntity>>> {
        val gs = (1..groups).map { GroupEntity(id = it.toLong(), name = "G$it", color = 0xFF6366F1, position = it, collapsed = it % 3 == 0) }
        var id = 0L
        val ts = gs.associate { g -> g.id to (1..tasksPer).map { TaskEntity(id = ++id, groupId = g.id, title = "T$id", startDay = d("2026-01-01") + id, endDay = d("2026-03-01") + id, position = it) } }
        val anns = ts.values.flatten().associate { t -> t.id to (1..3).map { AnnotationEntity(id = t.id * 10 + it, taskId = t.id, day = t.startDay + it, title = "a") } }
        return Triple(gs, ts, anns)
    }

    @Test fun layoutIsConsistentAndRowLookupMatches() {
        val (gs, ts, anns) = bigPlanning(30, 20) // 600 tâches, 1800 annotations
        val t0 = System.nanoTime()
        val layout = GanttLayout.build(gs, ts, ts, anns, { if (it.collapsed) 0f else 1f }, 40f, 48f)
        val ms = (System.nanoTime() - t0) / 1e6
        assertTrue("Mise en page trop lente : $ms ms", ms < 200)
        // Lignes contiguës (synchronisation intitulés / barres)
        var y = 0f
        layout.rows.forEach { assertEquals(y, it.top, 0.001f); y += it.height }
        assertEquals(y, layout.contentHeight, 0.001f)
        // Les groupes repliés n'affichent pas leurs tâches
        val collapsedIds = gs.filter { it.collapsed }.map { it.id }.toSet()
        assertTrue(layout.rows.filterIsInstance<GanttRow.Task>().none { it.task.groupId in collapsedIds })
        // Recherche dichotomique
        layout.rows.forEach { r ->
            assertEquals(r, layout.rowAt(r.top + r.height / 2))
            assertEquals(layout.rows.indexOf(r), layout.firstIndexFrom(r.top + 0.1f))
        }
    }

    @Test fun groupSummary() {
        val g = GroupEntity(id = 1, name = "G", color = 0, position = 0)
        val tasks = listOf(
            TaskEntity(id = 1, groupId = 1, title = "a", startDay = 10, endDay = 20, progress = 100, position = 0),
            TaskEntity(id = 2, groupId = 1, title = "b", startDay = 5, endDay = 40, progress = 50, position = 1),
            TaskEntity(id = 3, groupId = 1, title = "c", startDay = 15, endDay = 30, progress = 0, position = 2),
        )
        val m = mapOf(1L to tasks)
        val row = GanttLayout.build(listOf(g), m, m, emptyMap(), { 1f }, 40f, 48f).rows.first() as GanttRow.Group
        assertEquals(50, row.avgProgress)
        assertEquals(1, row.doneCount)
        assertEquals(3, row.taskCount)
        assertEquals(5L, row.spanStart)
        assertEquals(40L, row.spanEnd)
    }

    @Test fun markersClusterWhenCloseAndSplitWhenZoomed() {
        val anns = (0..4).map { AnnotationEntity(id = it.toLong(), taskId = 1, day = 100L + it, title = "a$it") }
        val zoomedOut = MarkerClustering.cluster(anns, { (it.day * 2f) }, 14f) // 2 px/jour
        assertEquals(1, zoomedOut.size)
        assertEquals(5, zoomedOut[0].items.size)
        val zoomedIn = MarkerClustering.cluster(anns, { (it.day * 44f) }, 14f) // 44 px/jour
        assertEquals(5, zoomedIn.size)
    }
}
