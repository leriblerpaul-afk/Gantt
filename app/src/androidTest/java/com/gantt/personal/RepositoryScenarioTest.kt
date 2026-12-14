package com.gantt.personal

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.data.db.EventKind
import com.gantt.personal.data.db.GanttDatabase
import com.gantt.personal.data.repo.PlanningRepository
import com.gantt.personal.domain.StatusRules
import com.gantt.personal.io.BackupCodec
import com.gantt.personal.io.ImportApplier
import com.gantt.personal.io.ResolvedGroup
import com.gantt.personal.io.ResolvedTask
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Scénarios de validation 1 à 6, 10, 12, 18, 19 sur une vraie base SQLite (Room). */
@RunWith(AndroidJUnit4::class)
class RepositoryScenarioTest {
    private lateinit var db: GanttDatabase
    private lateinit var repo: PlanningRepository
    private val today = StatusRules.today()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GanttDatabase::class.java).build()
        repo = PlanningRepository(db)
    }

    @After fun tearDown() = db.close()

    @Test fun groupsAndTasksLifecycle() = runBlocking {
        // 1. Création d'un groupe
        val g1 = repo.createGroup("Groupe A")
        val g2 = repo.createGroup("Groupe B")
        // 2. Création de plusieurs tâches
        val t1 = repo.createTask(g1, "Tâche 1", today, today + 10)
        val t2 = repo.createTask(g1, "Tâche 2", today + 5, today + 30)
        val t3 = repo.createTask(g1, "Tâche 3", today + 40, today + 40)
        var p = repo.planning.first()
        assertEquals(2, p.groups.size)
        assertEquals(listOf("Tâche 1", "Tâche 2", "Tâche 3"), p.tasksByGroup[g1]!!.sortedBy { it.position }.map { it.title })

        // 3. Modification des dates et de l'avancement (historique + date réelle d'achèvement)
        repo.updateTask(p.taskById[t1]!!.copy(startDay = today - 2, endDay = today + 12))
        repo.setProgress(t1, 40)
        repo.setProgress(t1, 100)
        p = repo.planning.first()
        val done = p.taskById[t1]!!
        assertEquals(today, done.completedDay)
        assertEquals("La fin prévue ne doit pas changer", today + 12, done.endDay)
        val ev = p.eventsByTask[t1]!!
        assertTrue(ev.any { it.kind == EventKind.DATES })
        val prog = ev.filter { it.kind == EventKind.PROGRESS }
        assertEquals("Changements rapprochés regroupés", 1, prog.size)
        assertEquals("0", prog[0].oldValue)
        assertEquals("100", prog[0].newValue)
        repo.setProgress(t1, 60)
        assertNull(repo.planning.first().taskById[t1]!!.completedDay)

        // 4. Déplacement vers un autre groupe
        repo.moveTaskToGroup(t2, g2)
        p = repo.planning.first()
        assertEquals(g2, p.taskById[t2]!!.groupId)

        // 5. Réorganisation des groupes et des tâches
        repo.moveGroup(g2, -1)
        p = repo.planning.first()
        assertEquals(listOf(g2, g1), p.groups.sortedBy { it.position }.map { it.id })
        repo.moveTask(t3, -1)
        p = repo.planning.first()
        assertEquals(listOf(t3, t1), p.tasksByGroup[g1]!!.sortedBy { it.position }.map { it.id })

        // 6. Repli et déploiement
        repo.setCollapsed(g1, true)
        assertTrue(repo.planning.first().groupById[g1]!!.collapsed)
        repo.setAllCollapsed(false)
        assertTrue(repo.planning.first().groups.none { it.collapsed })

        // Duplication, archivage, suppression + annulation
        val dup = repo.duplicateTask(t3)!!
        assertEquals("Tâche 3 (copie)", repo.planning.first().taskById[dup]!!.title)
        repo.setTaskArchived(dup, true)
        assertTrue(repo.planning.first().taskById[dup]!!.archived)
        repo.addAnnotation(AnnotationEntity(taskId = t3, day = today, title = "Note"))
        val snap = repo.deleteTask(t3)!!
        assertNull(repo.planning.first().taskById[t3])
        repo.restoreTask(snap)
        p = repo.planning.first()
        assertNotNull(p.taskById[t3])
        assertEquals("Annotations restaurées", 1, p.annotationsByTask[t3]!!.size)
    }

    @Test fun annotations() = runBlocking {
        val g = repo.createGroup("G")
        val t = repo.createTask(g, "Rencontre propriétaires", today - 7, today + 77)
        // 10. Ajout de plusieurs annotations datées (dont hors période)
        val a1 = repo.addAnnotation(AnnotationEntity(taskId = t, day = today, title = "Rencontre", type = "rencontre"))
        repo.addAnnotation(AnnotationEntity(taskId = t, day = today + 3, title = "Appel", type = "appel", progress = 25))
        repo.addAnnotation(AnnotationEntity(taskId = t, day = today + 200, title = "Hors période"))
        var p = repo.planning.first()
        assertEquals(3, p.annotationsByTask[t]!!.size)
        assertEquals("Le point d'avancement met à jour l'avancement", 25, p.taskById[t]!!.progress)
        // Une annotation sans avancement ne le modifie pas
        repo.addAnnotation(AnnotationEntity(taskId = t, day = today, title = "Simple note"))
        assertEquals(25, repo.planning.first().taskById[t]!!.progress)
        // 12. Modification et suppression
        val ann = repo.planning.first().annotationsByTask[t]!!.first { it.id == a1 }
        repo.updateAnnotation(ann.copy(title = "Rencontre modifiée", comment = "OK"))
        assertEquals("Rencontre modifiée", repo.planning.first().annotationsByTask[t]!!.first { it.id == a1 }.title)
        repo.deleteAnnotation(repo.planning.first().annotationsByTask[t]!!.first { it.id == a1 })
        p = repo.planning.first()
        assertEquals(3, p.annotationsByTask[t]!!.size)
    }

    @Test fun deleteGroupMoveOrCascade() = runBlocking {
        val g1 = repo.createGroup("A"); val g2 = repo.createGroup("B")
        val t1 = repo.createTask(g1, "x", today, today + 1)
        repo.createTask(g1, "y", today, today + 1)
        repo.deleteGroup(g1, moveTasksTo = g2)
        assertEquals(2, repo.planning.first().tasksByGroup[g2]!!.size)
        val snap = repo.deleteGroup(g2, moveTasksTo = null)!!
        assertTrue(repo.planning.first().tasks.isEmpty())
        repo.restoreGroup(snap)
        assertNotNull(repo.planning.first().taskById[t1])
    }

    @Test fun backupRestoreRoundTrip() = runBlocking {
        TestData.seedDemo(repo)
        val before = repo.exportAll()
        val json = BackupCodec.encode(before, "test")
        repo.replaceAll(BackupCodec.decode("""{"format":"gantt-backup","format_version":1}"""))
        assertTrue(repo.planning.first().tasks.isEmpty())
        repo.replaceAll(BackupCodec.decode(json))
        val after = repo.exportAll()
        assertEquals(before.groups, after.groups)
        assertEquals(before.tasks.size, after.tasks.size)
        assertEquals(before.annotations.size, after.annotations.size)
        assertEquals(before.tasks.map { it.title to it.endDay }, after.tasks.map { it.title to it.endDay })
    }

    @Test fun repeatedImportDoesNotDuplicate() = runBlocking {
        val importer = ImportApplier(repo)
        val groups = listOf(
            ResolvedGroup("Projet fictif Alpha", listOf(ResolvedTask("Diagnostic", 40, today, today + 30), ResolvedTask("Lancement", 100, today - 3, today - 3))),
            ResolvedGroup("Projet fictif Bêta", listOf(ResolvedTask("Inventaire", 0, today + 10, today + 90))),
        )
        val r1 = importer.apply(groups, updateExisting = true)
        assertEquals(2, r1.groupsCreated); assertEquals(3, r1.tasksCreated)
        val tid = repo.planning.first().tasks.first { it.title == "Diagnostic" }.id
        repo.addAnnotation(AnnotationEntity(taskId = tid, day = today, title = "à conserver"))
        val changed = listOf(ResolvedGroup("projet fictif alpha ", listOf(ResolvedTask("DIAGNOSTIC", 60, today, today + 45))))
        val r2 = importer.apply(changed + groups.drop(1), updateExisting = true)
        assertEquals(0, r2.groupsCreated); assertEquals(0, r2.tasksCreated); assertEquals(1, r2.tasksUpdated)
        val p = repo.planning.first()
        assertEquals(2, p.groups.size); assertEquals(3, p.tasks.size)
        assertEquals(60, p.taskById[tid]!!.progress)
        assertEquals(1, p.annotationsByTask[tid]!!.size)
    }

    @Test fun hundredsOfTasksPerformance() = runBlocking {
        val t0 = System.currentTimeMillis()
        repo.transaction {
            for (g in 1..20) {
                val gid = repo.createGroup("Groupe $g")
                for (i in 1..25) {
                    val id = repo.createTask(gid, "Tâche $g.$i", today + i, today + i * 5)
                    repo.addAnnotation(AnnotationEntity(taskId = id, day = today + i, title = "Note $i"))
                    repo.addAnnotation(AnnotationEntity(taskId = id, day = today + i + 2, title = "Note bis $i"))
                }
            }
        }
        val p = repo.planning.first()
        assertEquals(500, p.tasks.size)
        assertEquals(1000, p.annotationsByTask.values.sumOf { it.size })
        assertTrue("Insertion trop lente", System.currentTimeMillis() - t0 < 30_000)
    }
}
