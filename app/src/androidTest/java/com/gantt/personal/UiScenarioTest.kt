package com.gantt.personal

import android.content.pm.ActivityInfo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gantt.personal.data.prefs.ThemeMode
import com.gantt.personal.data.repo.FullData
import com.gantt.personal.gantt.GanttDims
import com.gantt.personal.ui.MainViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Parcours utilisateur réel dans l'application (émulateur) : création au doigt, gestes du
 * diagramme, fiche, annotation, liste, rotation, thème sombre. Produit des captures d'écran.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class UiScenarioTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val app get() = rule.activity.application as GanttApp
    private val vm get() = ViewModelProvider(rule.activity)[MainViewModel::class.java]

    @Before fun clean() = runBlocking {
        app.container.repository.replaceAll(FullData(emptyList(), emptyList(), emptyList(), emptyList()))
        app.container.settings.setTheme(ThemeMode.LIGHT)
        app.container.settings.setHideCompleted(false)
        rule.waitForIdle()
    }

    private fun waitText(text: String, ms: Long = 8000) =
        rule.waitUntil(ms) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test fun fullUserJourney() {
        // Écran vide puis création d'un groupe au doigt
        waitText("Votre planning est vide")
        TestData.screenshot("01_planning_vide")
        rule.onNodeWithTag("btn_create_group").performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("Groupe créé au doigt")
        rule.onNodeWithText("Créer").performClick()
        rule.waitUntil(8000) { rule.onAllNodesWithText("Groupe créé au doigt").fetchSemanticsNodes().isEmpty() && runBlocking { vm.repo.planning.first().groups.size == 1 } }

        // Création d'une tâche via le bouton +
        rule.onNodeWithTag("fab_new_task").performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("Tâche créée au doigt")
        rule.onNodeWithText("Créer la tâche").performClick()
        rule.waitUntil(8000) { runBlocking { vm.repo.planning.first().tasks.any { it.title == "Tâche créée au doigt" } } }

        // Données fictives supplémentaires pour la suite
        runBlocking { TestData.seedDemo(vm.repo) }
        rule.waitUntil(8000) { runBlocking { vm.repo.planning.first().tasks.size >= 10 } }
        rule.waitForIdle()
        TestData.screenshot("02_planning_portrait")

        // 7. Navigation horizontale et verticale
        val startBefore = vm.viewport.startDay
        rule.onNodeWithTag("gantt").performTouchInput { swipeLeft(startX = right * 0.9f, endX = right * 0.45f, durationMillis = 300) }
        rule.waitForIdle()
        assertTrue("Le glissement horizontal doit faire avancer le temps", vm.viewport.startDay > startBefore)
        rule.onNodeWithTag("gantt").performTouchInput { swipeUp(startY = bottom * 0.9f, endY = bottom * 0.6f, durationMillis = 300) }
        rule.waitForIdle()

        // 8. Zoom à deux doigts
        val ppdBefore = vm.viewport.ppdDp
        rule.onNodeWithTag("gantt").performTouchInput {
            pinch(
                Offset(centerX - 40f, centerY), Offset(centerX - 300f, centerY),
                Offset(centerX + 40f, centerY), Offset(centerX + 300f, centerY), durationMillis = 400,
            )
        }
        rule.waitForIdle()
        assertTrue("Le pincement doit zoomer", vm.viewport.ppdDp > ppdBefore * 1.5f)
        TestData.screenshot("03_planning_zoom")

        // Retour à aujourd'hui, échelle semaines
        rule.onNodeWithTag("btn_today").performClick()
        rule.mainClock.advanceTimeBy(800)
        rule.waitForIdle()

        // 13. Ouverture d'une fiche en touchant un intitulé, puis conservation de la position
        vm.viewport.scrollY = 0f
        rule.waitForIdle()
        val positionBefore = vm.viewport.startDay to vm.viewport.ppdDp
        val d = rule.density
        val x = with(d) { 60.dp.toPx() }
        val y = with(d) { (GanttDims.Header + GanttDims.GroupRow + GanttDims.TaskRow / 2).toPx() }
        rule.onNodeWithTag("gantt").performTouchInput { click(Offset(x, y)) }
        waitText("Ajouter un point d'avancement")
        TestData.screenshot("04_fiche_tache")

        // 10. Ajout d'un point d'avancement
        rule.onNodeWithText("Ajouter un point d'avancement").performClick()
        waitText("Titre court")
        rule.onNodeWithTag("annotation_title").performTextReplacement("Point ajouté au doigt")
        rule.waitForIdle()
        TestData.screenshot("05_point_avancement")
        rule.onNodeWithTag("annotation_save").performScrollTo().performClick()
        rule.waitForIdle()
        TestData.screenshot("05b_apres_enregistrer")
        rule.waitUntil(8000) { runBlocking { vm.repo.planning.first().annotationsByTask.values.flatten().any { it.title == "Point ajouté au doigt" } } }
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        rule.waitForIdle()
        rule.waitUntil(5000) { vm.openTaskId == null }
        assertEquals("La position du diagramme est conservée", positionBefore, vm.viewport.startDay to vm.viewport.ppdDp)

        // 9. Liste des tâches + recherche dans les annotations
        rule.onNodeWithTag("tab_TASKS").performClick()
        waitText("Rechercher")
        TestData.screenshot("06_liste_taches")
        rule.onNodeWithTag("search").performTextReplacement("ajouté au doigt")
        waitText("Point ajouté au doigt")
        rule.onNodeWithContentDescription("Effacer").performClick()

        // Paramètres
        rule.onNodeWithTag("tab_SETTINGS").performClick()
        waitText("Importer un fichier Excel")
        TestData.screenshot("07_parametres")

        // 22. Thème sombre
        rule.onNodeWithTag("tab_PLANNING").performClick()
        vm.setTheme(ThemeMode.DARK)
        rule.waitForIdle()
        Thread.sleep(600)
        TestData.screenshot("08_planning_sombre")
        vm.setTheme(ThemeMode.LIGHT)

        // 9. Paysage : la vue est conservée
        val keep = vm.viewport.ppdDp
        rule.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        Thread.sleep(1500)
        rule.waitForIdle()
        TestData.screenshot("09_planning_paysage")
        assertEquals("Le zoom est conservé après rotation", keep, vm.viewport.ppdDp, 0.01f)
        vm.fullscreen = true
        rule.waitForIdle()
        TestData.screenshot("10_plein_ecran_paysage")
        vm.fullscreen = false
        rule.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        Thread.sleep(1000)
        rule.waitForIdle()
        assertNotEquals(0, runBlocking { vm.repo.planning.first().tasks.size })
    }
}
