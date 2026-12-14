package com.gantt.personal.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * Base locale. RÈGLES DE MIGRATION (à respecter pour chaque nouvelle version) :
 *  1. incrémenter [VERSION] ;
 *  2. ajouter une [Migration] explicite dans [MIGRATIONS] (ou une AutoMigration) ;
 *  3. ne JAMAIS utiliser fallbackToDestructiveMigration : les données de l'utilisateur
 *     ne doivent jamais être supprimées lors d'une mise à jour ;
 *  4. le schéma JSON exporté dans app/schemas/ doit être commité (tests de migration).
 */
@Database(
    entities = [GroupEntity::class, TaskEntity::class, AnnotationEntity::class, TaskEventEntity::class],
    version = GanttDatabase.VERSION,
    exportSchema = true,
)
abstract class GanttDatabase : RoomDatabase() {
    abstract fun groups(): GroupDao
    abstract fun tasks(): TaskDao
    abstract fun annotations(): AnnotationDao
    abstract fun events(): TaskEventDao

    companion object {
        const val VERSION = 1
        const val NAME = "gantt.db"

        /** Migrations futures (ex. MIGRATION_1_2). */
        val MIGRATIONS: Array<Migration> = arrayOf()

        fun build(context: Context): GanttDatabase =
            Room.databaseBuilder(context.applicationContext, GanttDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}
