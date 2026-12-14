package com.gantt.personal

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.data.repo.PlanningRepository
import com.gantt.personal.domain.StatusRules
import java.io.File

/** Données de démonstration ENTIÈREMENT FICTIVES (aucune donnée professionnelle réelle). */
object TestData {
    suspend fun seedDemo(repo: PlanningRepository) {
        val t = StatusRules.today()
        val g1 = repo.createGroup("Projet fictif — Restauration de berges")
        val g2 = repo.createGroup("Projet fictif — Zones humides")
        val g3 = repo.createGroup("Thématique fictive — Suivi réglementaire")
        val a = repo.createTask(g1, "Diagnostic écologique", t - 60, t - 10, 100)
        val b = repo.createTask(g1, "Rencontre propriétaires et exploitants", t - 7, t + 77, 40)
        repo.createTask(g1, "Dossier de consultation", t + 20, t + 110, 0)
        repo.createTask(g1, "Comité de pilotage", t + 45, t + 45, 0)
        val c = repo.createTask(g2, "Inventaires faune-flore", t - 90, t - 5, 70)
        repo.createTask(g2, "Étude hydraulique", t - 20, t + 160, 15)
        repo.createTask(g2, "Rédaction rapport phase 2 (plan d'actions)", t + 30, t + 290, 0)
        val d = repo.createTask(g3, "Déclaration au titre de la loi sur l'eau", t - 30, t + 30, 0)
        repo.createTask(g3, "Bilan annuel", t + 200, t + 230, 0)
        repo.taskDao.byId(d)?.let { repo.updateTask(it.copy(blocked = true, blockedReason = "Attente du vote du budget")) }
        listOf(
            AnnotationEntity(taskId = b, day = t - 1, title = "Premier propriétaire rencontré", comment = "Favorable au projet", type = "rencontre"),
            AnnotationEntity(taskId = b, day = t + 0, title = "Appel exploitant", type = "appel", progress = 40),
            AnnotationEntity(taskId = b, day = t + 0, title = "Relance par courriel", type = "courriel"),
            AnnotationEntity(taskId = b, day = t - 5, title = "Visite de terrain", type = "terrain"),
            AnnotationEntity(taskId = a, day = t - 30, title = "Rapport transmis", type = "document"),
            AnnotationEntity(taskId = c, day = t - 40, title = "Point de vigilance : accès parcelle", type = "vigilance"),
        ).forEach { repo.addAnnotation(it) }
    }

    fun screenshot(name: String) {
        val inst = InstrumentationRegistry.getInstrumentation()
        inst.waitForIdleSync()
        Thread.sleep(700)
        val bmp: Bitmap = inst.uiAutomation.takeScreenshot() ?: return
        val dir = File(inst.targetContext.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
