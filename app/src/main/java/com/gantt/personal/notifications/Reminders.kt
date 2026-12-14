package com.gantt.personal.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gantt.personal.GanttApp
import com.gantt.personal.MainActivity
import com.gantt.personal.R
import com.gantt.personal.data.prefs.Settings
import com.gantt.personal.domain.Dates
import com.gantt.personal.domain.StatusRules
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

/**
 * Rappels locaux entièrement facultatifs (désactivés par défaut).
 * Une seule notification de synthèse par jour au maximum : jamais une notification par tâche.
 */
object Reminders {
    const val CHANNEL = "reminders"
    private const val DAILY = "gantt-daily-reminder"
    private const val WEEKLY = "gantt-weekly-reminder"

    fun createChannel(context: Context) {
        val ch = NotificationChannel(CHANNEL, context.getString(R.string.notif_channel_reminders), NotificationManager.IMPORTANCE_DEFAULT)
        ch.description = context.getString(R.string.notif_channel_reminders_desc)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    fun reschedule(context: Context, s: Settings) {
        val wm = WorkManager.getInstance(context)
        if (s.remindersEnabled) {
            val delay = Duration.between(LocalDateTime.now(), nextAt(LocalTime.of(8, 0), null)).toMinutes()
            wm.enqueueUniquePeriodicWork(
                DAILY, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<DeadlineWorker>(1, TimeUnit.DAYS).setInitialDelay(delay, TimeUnit.MINUTES).build(),
            )
        } else {
            wm.cancelUniqueWork(DAILY)
        }
        if (s.weeklyReminder) {
            val delay = Duration.between(LocalDateTime.now(), nextAt(LocalTime.of(9, 0), DayOfWeek.MONDAY)).toMinutes()
            wm.enqueueUniquePeriodicWork(
                WEEKLY, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<WeeklyWorker>(7, TimeUnit.DAYS).setInitialDelay(delay, TimeUnit.MINUTES).build(),
            )
        } else {
            wm.cancelUniqueWork(WEEKLY)
        }
    }

    private fun nextAt(time: LocalTime, dow: DayOfWeek?): LocalDateTime {
        val now = LocalDateTime.now()
        var d = LocalDate.now()
        if (dow != null) d = d.with(TemporalAdjusters.nextOrSame(dow))
        var t = d.atTime(time)
        if (!t.isAfter(now)) t = if (dow != null) t.plusWeeks(1) else t.plusDays(1)
        return t
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notify(context: Context, id: Int, title: String, text: String) {
        if (!canNotify(context)) return
        val intent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_gantt)
            .setColor(0xFF6366F1.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (_: SecurityException) {
        }
    }
}

/** Synthèse quotidienne : échéances proches, échéances du jour et rappels personnalisés. */
class DeadlineWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as GanttApp).container
        val s = c.settings.current()
        if (!s.remindersEnabled) return Result.success()
        val today = StatusRules.today()
        val data = c.repository.exportAll()
        val activeGroups = data.groups.filter { !it.archived }.map { it.id }.toSet()
        val tasks = data.tasks.filter { !it.archived && it.groupId in activeGroups && it.progress < 100 }
        val dueToday = tasks.filter { it.endDay == today }
        val dueSoon = tasks.filter { it.endDay > today && it.endDay - today <= s.reminderDaysBefore }
        val custom = tasks.filter { it.reminderDay == today }
        val lines = buildList {
            dueToday.forEach { add("Aujourd'hui : ${it.title}") }
            dueSoon.sortedBy { it.endDay }.forEach { add("${Dates.compact(it.endDay)} : ${it.title}") }
            custom.filter { it !in dueToday }.forEach { add("Rappel : ${it.title}") }
        }
        if (lines.isNotEmpty()) {
            val title = when {
                dueToday.isNotEmpty() -> "${dueToday.size} échéance(s) aujourd'hui"
                dueSoon.isNotEmpty() -> "${dueSoon.size} échéance(s) à venir"
                else -> "Rappel Gantt"
            }
            Reminders.notify(applicationContext, 1001, title, lines.take(8).joinToString("\n"))
        }
        return Result.success()
    }
}

class WeeklyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val s = (applicationContext as GanttApp).container.settings.current()
        if (s.weeklyReminder) Reminders.notify(applicationContext, 1002, "Mise à jour du planning", "Prenez une minute pour mettre à jour l'avancement de vos tâches.")
        return Result.success()
    }
}
