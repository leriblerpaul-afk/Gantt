package com.gantt.personal

import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.data.db.EventKind
import com.gantt.personal.data.db.GroupEntity
import com.gantt.personal.data.db.TaskEntity
import com.gantt.personal.data.db.TaskEventEntity
import com.gantt.personal.data.repo.FullData
import com.gantt.personal.io.BackupCodec
import com.gantt.personal.io.BackupFormatException
import com.gantt.personal.io.PlanningXlsx
import com.gantt.personal.io.XlsxReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate

class ExportRoundTripTest {
    private fun d(s: String) = LocalDate.parse(s).toEpochDay()

    private fun sample(n: Int = 3): FullData {
        val groups = (1..n).map { GroupEntity(id = it.toLong(), name = "Groupe fictif $it & <spécial>", color = 0xFF6366F1, position = it - 1, collapsed = it == 2) }
        val tasks = (1..n * 5).map {
            TaskEntity(
                id = it.toLong(), groupId = ((it - 1) % n + 1).toLong(), title = "Tâche n°$it « test »",
                startDay = d("2026-12-01") + it, endDay = d("2027-02-01") + it * 3, progress = (it * 7) % 101,
                notes = "Ligne 1\nLigne 2", priority = it % 4, blocked = it % 5 == 0, blockedReason = if (it % 5 == 0) "Attente budget" else "",
                completedDay = if ((it * 7) % 101 == 100) d("2027-01-01") else null, position = it, color = if (it == 3) 0xFF14B8A6 else null,
            )
        }
        val annotations = (1..n * 4).map {
            AnnotationEntity(id = it.toLong(), taskId = ((it - 1) % (n * 5) + 1).toLong(), day = d("2026-12-14") + it, title = "Point $it", comment = "Commentaire <$it>", type = if (it % 2 == 0) "appel" else null, progress = if (it % 3 == 0) 40 else null)
        }
        val events = listOf(TaskEventEntity(id = 1, taskId = 1, day = d("2026-12-14"), timestamp = 1L, kind = EventKind.PROGRESS, oldValue = "25", newValue = "40"))
        return FullData(groups, tasks, annotations, events)
    }

    @Test fun jsonRoundTripIsLossless() {
        val data = sample()
        val json = BackupCodec.encode(data, "1.0.0")
        assertTrue(json.isNotBlank())
        val back = BackupCodec.decode(json)
        assertEquals(data.groups, back.groups.map { it.copy(createdAt = it.createdAt) })
        assertEquals(data.tasks.map { it.copy(createdAt = 0, updatedAt = 0) }, back.tasks.map { it.copy(createdAt = 0, updatedAt = 0) })
        assertEquals(data.annotations.map { it.copy(createdAt = 0) }, back.annotations.map { it.copy(createdAt = 0) })
        assertEquals(data.events, back.events)
    }

    @Test(expected = BackupFormatException::class)
    fun rejectsForeignJson() {
        BackupCodec.decode("""{"hello":"world"}""")
    }

    @Test(expected = BackupFormatException::class)
    fun rejectsGarbage() {
        BackupCodec.decode("pas du json")
    }

    @Test fun xlsxExportIsValidAndReimportable() {
        val data = sample()
        val out = ByteArrayOutputStream()
        PlanningXlsx.write(data, out, today = d("2026-12-14"))
        val bytes = out.toByteArray()
        assertTrue(bytes.size > 1000)
        val wb = XlsxReader.read(ByteArrayInputStream(bytes))
        assertEquals(listOf("Tâches", "Groupes", "Annotations", "Historique"), wb.sheetNames)
        val p = PlanningXlsx.parseExport(wb)
        assertNotNull(p)
        assertEquals(data.tasks.size, p!!.taskCount)
        assertEquals(data.groups.size, p.groups.size)
        val byTitle = p.groups.flatMap { it.tasks }.associateBy { it.title }
        data.tasks.forEach { t ->
            val r = byTitle[t.title]!!
            assertEquals(t.startDay, r.start.day)
            assertEquals(t.endDay, r.end.day)
            assertEquals(t.progress, r.progress)
        }
        val ann = wb.sheetLike("Annotations")!!
        assertEquals(data.annotations.size, ann.rowNumbers.count { it > 1 })
    }

    @Test fun largeExportStaysFast() {
        val data = sample(40) // 200 tâches, 160 annotations
        val t0 = System.currentTimeMillis()
        val json = BackupCodec.encode(data, "1.0.0")
        BackupCodec.decode(json)
        val out = ByteArrayOutputStream()
        PlanningXlsx.write(data, out)
        PlanningXlsx.parseExport(XlsxReader.read(ByteArrayInputStream(out.toByteArray())))
        assertTrue("Export/réimport trop lent", System.currentTimeMillis() - t0 < 5000)
    }
}
