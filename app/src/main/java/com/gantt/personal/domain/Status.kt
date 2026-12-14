package com.gantt.personal.domain

import java.time.LocalDate

/** Statut temporel déduit automatiquement des dates et de l'avancement. */
enum class TimeStatus(val label: String) {
    UPCOMING("À venir"),
    IN_PROGRESS("En cours"),
    DONE("Terminée"),
    LATE("En retard"),
}

/**
 * État complet d'une tâche : le statut temporel est conservé en parallèle du blocage
 * pour ne jamais masquer un retard.
 */
data class TaskState(
    val time: TimeStatus,
    /** Période commencée mais avancement encore à 0 %. */
    val notStarted: Boolean,
    val blocked: Boolean,
)

object StatusRules {
    fun timeStatus(startDay: Long, endDay: Long, progress: Int, today: Long): TimeStatus = when {
        progress >= 100 -> TimeStatus.DONE
        today > endDay -> TimeStatus.LATE
        today < startDay -> TimeStatus.UPCOMING
        else -> TimeStatus.IN_PROGRESS
    }

    fun state(startDay: Long, endDay: Long, progress: Int, blocked: Boolean, today: Long): TaskState {
        val t = timeStatus(startDay, endDay, progress, today)
        val notStarted = progress <= 0 && today >= startDay && t != TimeStatus.DONE
        return TaskState(t, notStarted, blocked)
    }

    /** Durée en jours calendaires, bornes incluses (une tâche du 1er au 1er dure 1 jour). */
    fun durationDays(startDay: Long, endDay: Long): Long = (endDay - startDay) + 1

    fun today(): Long = LocalDate.now().toEpochDay()
}
