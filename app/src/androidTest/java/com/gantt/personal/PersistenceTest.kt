package com.gantt.personal

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gantt.personal.data.db.GanttDatabase
import com.gantt.personal.data.repo.PlanningRepository
import com.gantt.personal.domain.StatusRules
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PersistenceTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), GanttDatabase::class.java)

    /** 14-15. Fermeture / réouverture : les données sont conservées sur disque. */
    @Test fun dataSurvivesReopen() = runBlocking {
        val name = "persist-test.db"
        ctx.deleteDatabase(name)
        val db1 = Room.databaseBuilder(ctx, GanttDatabase::class.java, name).build()
        val repo1 = PlanningRepository(db1)
        val g = repo1.createGroup("Persistant")
        repo1.createTask(g, "Tâche persistante", StatusRules.today(), StatusRules.today() + 3, 30)
        db1.close()

        val db2 = Room.databaseBuilder(ctx, GanttDatabase::class.java, name).addMigrations(*GanttDatabase.MIGRATIONS).build()
        val p = PlanningRepository(db2).planning.first()
        assertEquals("Persistant", p.groups.single().name)
        assertEquals(30, p.tasks.single().progress)
        db2.close()
        ctx.deleteDatabase(name)
        Unit
    }

    /** Le schéma exporté (app/schemas) correspond bien à la base : socle des futures migrations. */
    @Test fun schemaV1IsValid() {
        val name = "migration-test.db"
        helper.createDatabase(name, 1).apply {
            execSQL("INSERT INTO groups (id, name, color, position, collapsed, archived, created_at) VALUES (1, 'G', 0, 0, 0, 0, 0)")
            close()
        }
        helper.runMigrationsAndValidate(name, GanttDatabase.VERSION, true, *GanttDatabase.MIGRATIONS)
    }
}
