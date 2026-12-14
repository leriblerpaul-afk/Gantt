package com.gantt.personal.gantt

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.IsoFields
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

/** Niveaux de lecture, définis par une densité de référence (dp par jour). */
enum class Scale(val label: String, val pxPerDayDp: Float) {
    DAYS("Jours", 44f),
    WEEKS("Semaines", 13f),
    MONTHS("Mois", 3.6f),
    QUARTERS("Trimestres", 1.25f),
    YEARS("Années", 0.42f);

    companion object {
        const val MIN_PPD = 0.1f
        const val MAX_PPD = 140f

        /** Échelle la plus proche (en échelle logarithmique) d'une densité donnée. */
        fun nearest(ppdDp: Float): Scale = entries.minBy { abs(ln(it.pxPerDayDp / ppdDp)) }
    }
}

enum class AxisUnit { DAY, WEEK, MONTH, QUARTER, YEAR }

/** Une graduation : intervalle [startDay, endDay[ et son libellé. */
data class Tick(val startDay: Long, val endDay: Long, val label: String, val strong: Boolean = false)

data class HeaderSpec(val top: AxisUnit?, val bottom: AxisUnit)

object TimeAxis {
    private val FR = Locale.FRENCH

    /** Choisit les deux niveaux d'en-tête adaptés à la densité (dp par jour). */
    fun headerFor(ppdDp: Float): HeaderSpec = when {
        ppdDp >= 20f -> HeaderSpec(AxisUnit.MONTH, AxisUnit.DAY)
        ppdDp >= 5f -> HeaderSpec(AxisUnit.MONTH, AxisUnit.WEEK)
        ppdDp >= 1.6f -> HeaderSpec(AxisUnit.YEAR, AxisUnit.MONTH)
        ppdDp >= 0.55f -> HeaderSpec(AxisUnit.YEAR, AxisUnit.QUARTER)
        else -> HeaderSpec(null, AxisUnit.YEAR)
    }

    fun unitStart(day: Long, unit: AxisUnit): Long {
        val d = LocalDate.ofEpochDay(day)
        return when (unit) {
            AxisUnit.DAY -> day
            AxisUnit.WEEK -> d.with(DayOfWeek.MONDAY).let { if (it.isAfter(d)) it.minusWeeks(1) else it }.toEpochDay()
            AxisUnit.MONTH -> d.withDayOfMonth(1).toEpochDay()
            AxisUnit.QUARTER -> LocalDate.of(d.year, ((d.monthValue - 1) / 3) * 3 + 1, 1).toEpochDay()
            AxisUnit.YEAR -> LocalDate.of(d.year, 1, 1).toEpochDay()
        }
    }

    fun next(day: Long, unit: AxisUnit): Long {
        val d = LocalDate.ofEpochDay(day)
        return when (unit) {
            AxisUnit.DAY -> day + 1
            AxisUnit.WEEK -> day + 7
            AxisUnit.MONTH -> d.plusMonths(1).toEpochDay()
            AxisUnit.QUARTER -> d.plusMonths(3).toEpochDay()
            AxisUnit.YEAR -> d.plusYears(1).toEpochDay()
        }
    }

    /**
     * Graduations couvrant [fromDay, toDay]. [widthDpPerDay] permet de choisir un libellé
     * court ou long selon la place disponible.
     */
    fun ticks(unit: AxisUnit, fromDay: Long, toDay: Long, ppdDp: Float): List<Tick> {
        val out = ArrayList<Tick>()
        var s = unitStart(fromDay, unit)
        var guard = 0
        while (s <= toDay && guard++ < 2000) {
            val e = next(s, unit)
            out += Tick(s, e, label(unit, s, (e - s) * ppdDp), strong = isStrong(unit, s))
            s = e
        }
        return out
    }

    private fun isStrong(unit: AxisUnit, s: Long): Boolean {
        val d = LocalDate.ofEpochDay(s)
        return when (unit) {
            AxisUnit.DAY -> d.dayOfWeek == DayOfWeek.MONDAY
            AxisUnit.WEEK -> d.dayOfMonth <= 7
            AxisUnit.MONTH -> d.monthValue == 1
            AxisUnit.QUARTER -> d.monthValue == 1
            AxisUnit.YEAR -> true
        }
    }

    /** Libellé adapté à la largeur disponible (en dp). */
    fun label(unit: AxisUnit, s: Long, widthDp: Float): String {
        val d = LocalDate.ofEpochDay(s)
        return when (unit) {
            AxisUnit.DAY -> if (widthDp >= 34f) "${d.dayOfWeek.getDisplayName(TextStyle.NARROW, FR).uppercase(FR)} ${d.dayOfMonth}" else d.dayOfMonth.toString()
            AxisUnit.WEEK -> when {
                widthDp >= 90f -> "Sem. ${d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)} · ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, FR)}"
                widthDp >= 44f -> "S${d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)} · ${d.dayOfMonth}"
                else -> d.dayOfMonth.toString()
            }
            AxisUnit.MONTH -> when {
                widthDp >= 130f -> "${d.month.getDisplayName(TextStyle.FULL, FR).cap()} ${d.year}"
                widthDp >= 62f -> d.month.getDisplayName(TextStyle.FULL, FR).cap()
                widthDp >= 30f -> d.month.getDisplayName(TextStyle.SHORT, FR).cap()
                else -> d.month.getDisplayName(TextStyle.NARROW, FR).uppercase(FR)
            }
            AxisUnit.QUARTER -> if (widthDp >= 70f) "T${(d.monthValue - 1) / 3 + 1} ${d.year}" else "T${(d.monthValue - 1) / 3 + 1}"
            AxisUnit.YEAR -> d.year.toString()
        }
    }

    private fun String.cap() = replaceFirstChar { it.titlecase(FR) }
}
