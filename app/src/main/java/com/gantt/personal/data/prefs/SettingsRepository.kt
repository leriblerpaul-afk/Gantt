package com.gantt.personal.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) { SYSTEM("Automatique"), LIGHT("Clair"), DARK("Sombre") }

enum class TaskFilter(val label: String) {
    ALL("Toutes"), IN_PROGRESS("En cours"), UPCOMING("À venir"), DONE("Terminées"), LATE("En retard"), WAITING("En attente"),
}

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val hideCompleted: Boolean = false,
    val filter: TaskFilter = TaskFilter.ALL,
    /** 0 = tous les groupes. */
    val groupFilter: Long = 0L,
    val summaryExpanded: Boolean = true,
    val pxPerDayDp: Float = 0f,
    val remindersEnabled: Boolean = false,
    val reminderDaysBefore: Int = 2,
    val weeklyReminder: Boolean = false,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val hideCompleted = booleanPreferencesKey("hide_completed")
        val filter = stringPreferencesKey("filter")
        val groupFilter = longPreferencesKey("group_filter")
        val summaryExpanded = booleanPreferencesKey("summary_expanded")
        val pxPerDay = floatPreferencesKey("px_per_day_dp")
        val remindersEnabled = booleanPreferencesKey("reminders_enabled")
        val reminderDaysBefore = longPreferencesKey("reminder_days_before")
        val weeklyReminder = booleanPreferencesKey("weekly_reminder")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p -> p.toSettings() }

    suspend fun current(): Settings = settings.first()

    private fun Preferences.toSettings() = Settings(
        theme = this[K.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        hideCompleted = this[K.hideCompleted] ?: false,
        filter = this[K.filter]?.let { runCatching { TaskFilter.valueOf(it) }.getOrNull() } ?: TaskFilter.ALL,
        groupFilter = this[K.groupFilter] ?: 0L,
        summaryExpanded = this[K.summaryExpanded] ?: true,
        pxPerDayDp = this[K.pxPerDay] ?: 0f,
        remindersEnabled = this[K.remindersEnabled] ?: false,
        reminderDaysBefore = (this[K.reminderDaysBefore] ?: 2L).toInt(),
        weeklyReminder = this[K.weeklyReminder] ?: false,
    )

    suspend fun setTheme(v: ThemeMode) = context.dataStore.edit { it[K.theme] = v.name }
    suspend fun setHideCompleted(v: Boolean) = context.dataStore.edit { it[K.hideCompleted] = v }
    suspend fun setFilter(v: TaskFilter) = context.dataStore.edit { it[K.filter] = v.name }
    suspend fun setGroupFilter(v: Long) = context.dataStore.edit { it[K.groupFilter] = v }
    suspend fun setSummaryExpanded(v: Boolean) = context.dataStore.edit { it[K.summaryExpanded] = v }
    suspend fun setPxPerDay(v: Float) = context.dataStore.edit { it[K.pxPerDay] = v }
    suspend fun setRemindersEnabled(v: Boolean) = context.dataStore.edit { it[K.remindersEnabled] = v }
    suspend fun setReminderDaysBefore(v: Int) = context.dataStore.edit { it[K.reminderDaysBefore] = v.toLong() }
    suspend fun setWeeklyReminder(v: Boolean) = context.dataStore.edit { it[K.weeklyReminder] = v }
}
