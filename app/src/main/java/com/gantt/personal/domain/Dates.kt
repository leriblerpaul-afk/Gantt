package com.gantt.personal.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object Dates {
    val FR: Locale = Locale.FRENCH
    private val full = DateTimeFormatter.ofPattern("d MMMM yyyy", FR)
    private val short = DateTimeFormatter.ofPattern("d MMM yyyy", FR)
    private val shortNoYear = DateTimeFormatter.ofPattern("d MMM", FR)
    private val numeric = DateTimeFormatter.ofPattern("dd/MM/yyyy", FR)

    fun of(day: Long): LocalDate = LocalDate.ofEpochDay(day)
    fun full(day: Long): String = of(day).format(full)
    fun short(day: Long): String = of(day).format(short)
    fun numeric(day: Long): String = of(day).format(numeric)

    /** « 7 déc. » si l'année est l'année courante, sinon « 7 déc. 2027 ». */
    fun compact(day: Long, today: Long = StatusRules.today()): String {
        val d = of(day)
        return if (d.year == of(today).year) d.format(shortNoYear) else d.format(short)
    }

    fun range(start: Long, end: Long): String =
        if (start == end) short(start) else "${compact(start)} → ${compact(end)}"

    fun relative(day: Long, today: Long = StatusRules.today()): String {
        val diff = day - today
        return when {
            diff == 0L -> "aujourd'hui"
            diff == 1L -> "demain"
            diff == -1L -> "hier"
            diff > 1 -> "dans $diff j"
            else -> "il y a ${-diff} j"
        }
    }
}
