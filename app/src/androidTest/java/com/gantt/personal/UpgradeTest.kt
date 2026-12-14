package com.gantt.personal

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Scénario 20 (mise à jour de l'APK sans perte de données), exécuté en deux temps par le script
 * CI : [UpgradeSeed] avec la version N, installation par-dessus (adb install -r) de la version
 * N+1, puis [UpgradeVerify].
 */
@RunWith(AndroidJUnit4::class)
class UpgradeSeed {
    @Test fun seed() = runBlocking {
        val repo = (ApplicationProvider.getApplicationContext<GanttApp>()).container.repository
        repo.replaceAll(com.gantt.personal.data.repo.FullData(emptyList(), emptyList(), emptyList(), emptyList()))
        TestData.seedDemo(repo)
        val g = repo.createGroup("Marqueur de mise à jour")
        repo.createTask(g, "Doit survivre à la mise à jour", 20000, 20010, 42)
        assertTrue(repo.planning.first().tasks.size >= 10)
    }
}

@RunWith(AndroidJUnit4::class)
class UpgradeVerify {
    @Test fun verify() = runBlocking {
        val repo = (ApplicationProvider.getApplicationContext<GanttApp>()).container.repository
        val p = repo.planning.first()
        val t = p.tasks.single { it.title == "Doit survivre à la mise à jour" }
        assertEquals(42, t.progress)
        assertEquals(10, p.tasks.size)
        assertTrue(p.annotationsByTask.values.sumOf { it.size } >= 6)
    }
}
