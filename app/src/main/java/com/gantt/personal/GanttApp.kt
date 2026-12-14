package com.gantt.personal

import android.app.Application
import com.gantt.personal.data.db.GanttDatabase
import com.gantt.personal.data.prefs.SettingsRepository
import com.gantt.personal.data.repo.PlanningRepository
import com.gantt.personal.io.BackupManager
import com.gantt.personal.io.ImportApplier
import com.gantt.personal.notifications.Reminders

/** Conteneur de dépendances minimal (pas de framework d'injection : inutile ici). */
class AppContainer(app: Application) {
    val database: GanttDatabase by lazy { GanttDatabase.build(app) }
    val repository: PlanningRepository by lazy { PlanningRepository(database) }
    val settings: SettingsRepository by lazy { SettingsRepository(app) }
    val backups: BackupManager by lazy { BackupManager(app, repository) }
    val importer: ImportApplier by lazy { ImportApplier(repository) }
}

class GanttApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Reminders.createChannel(this)
    }
}
