package com.gantt.personal.gantt

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import com.gantt.personal.domain.StatusRules
import kotlin.math.exp
import kotlin.math.ln

/**
 * État de la vue du diagramme : jour affiché au bord gauche de la frise, densité (dp par jour)
 * et défilement vertical. Conservé dans le ViewModel : il survit aux rotations, à l'ouverture
 * des fiches et aux modifications de données (jamais de retour intempestif au début).
 */
@Stable
class GanttViewport(initialPpdDp: Float = Scale.MONTHS.pxPerDayDp) {
    var startDay by mutableDoubleStateOf(StatusRules.today() - 20.0)
    var ppdDp by mutableFloatStateOf(initialPpdDp)
    var scrollY by mutableFloatStateOf(0f)

    /** Renseignés par le diagramme à chaque mesure. */
    var density: Float = 1f
    var timelineWidthPx: Float = 0f
    var maxScrollY: Float = 0f

    val ppdPx: Float get() = ppdDp * density
    val scale: Scale get() = Scale.nearest(ppdDp)

    fun panBy(dxPx: Float, dyPx: Float) {
        if (dxPx != 0f) startDay = (startDay - dxPx / ppdPx).coerceIn(MIN_DAY, MAX_DAY)
        if (dyPx != 0f) scrollY = (scrollY - dyPx).coerceIn(0f, maxScrollY)
    }

    /** Zoom horizontal centré sur [focusX] (pixels depuis le bord gauche de la frise). */
    fun zoomAround(focusX: Float, factor: Float) {
        if (factor == 1f || factor.isNaN()) return
        val dayAtFocus = startDay + focusX / ppdPx
        ppdDp = (ppdDp * factor).coerceIn(Scale.MIN_PPD, Scale.MAX_PPD)
        startDay = (dayAtFocus - focusX / ppdPx).coerceIn(MIN_DAY, MAX_DAY)
    }

    fun clampScroll() {
        scrollY = scrollY.coerceIn(0f, maxScrollY)
    }

    val centerDay: Double get() = startDay + (timelineWidthPx / 2f) / ppdPx

    /** Animation douce vers une position et une densité (interpolation logarithmique du zoom). */
    suspend fun animateTo(targetStart: Double, targetPpdDp: Float, instant: Boolean = false) {
        val tPpd = targetPpdDp.coerceIn(Scale.MIN_PPD, Scale.MAX_PPD)
        if (instant) {
            ppdDp = tPpd; startDay = targetStart; return
        }
        val s0 = startDay
        val p0 = ppdDp
        val lp0 = ln(p0.toDouble())
        val lp1 = ln(tPpd.toDouble())
        // On interpole le jour central pour un mouvement naturel.
        val w = timelineWidthPx / density
        val c0 = s0 + (w / 2) / p0
        val c1 = targetStart + (w / 2) / tPpd
        val anim = Animatable(0f)
        anim.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) {
            val t = value.toDouble()
            val p = exp(lp0 + (lp1 - lp0) * t).toFloat()
            val c = c0 + (c1 - c0) * t
            ppdDp = p
            startDay = c - (w / 2) / p
        }
    }

    /** Place [day] à environ un tiers de la largeur visible. */
    suspend fun goTo(day: Long, instant: Boolean = false) {
        val w = timelineWidthPx / density
        animateTo(day - (w * 0.33) / ppdDp, ppdDp, instant)
    }

    suspend fun setScale(scale: Scale, instant: Boolean = false) {
        val w = timelineWidthPx / density
        val c = centerDay
        animateTo(c - (w / 2) / scale.pxPerDayDp, scale.pxPerDayDp, instant)
    }

    /** Affiche l'ensemble de la période [from, to] avec une petite marge. */
    suspend fun fit(from: Long, to: Long, instant: Boolean = false) {
        val w = (timelineWidthPx / density).coerceAtLeast(100f)
        val span = (to - from + 1).coerceAtLeast(7)
        val margin = span * 0.06 + 2
        val ppd = (w / (span + 2 * margin)).toFloat()
        animateTo(from - margin, ppd, instant)
    }

    companion object {
        private val MIN_DAY = -25_000.0 // ~1901
        private val MAX_DAY = 75_000.0 // ~2175
    }
}
