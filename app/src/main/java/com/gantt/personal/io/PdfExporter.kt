package com.gantt.personal.io

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextUtils
import android.text.TextPaint
import com.gantt.personal.data.repo.FullData
import com.gantt.personal.domain.Dates
import com.gantt.personal.domain.StatusRules
import com.gantt.personal.domain.TimeStatus
import com.gantt.personal.gantt.AxisUnit
import com.gantt.personal.gantt.TimeAxis
import java.io.OutputStream
import java.time.LocalDate

/**
 * Exportation PDF du diagramme (A4 paysage, plusieurs pages si nécessaire), dessinée directement
 * à partir des données, pour une période et des groupes choisis.
 */
object PdfExporter {
    private const val W = 842f
    private const val H = 595f
    private const val M = 28f
    private const val LABEL_W = 210f
    private const val HEADER_H = 34f
    private const val ROW_H = 20f
    private const val GROUP_H = 22f

    fun export(data: FullData, groupIds: Set<Long>, from: Long, to: Long, out: OutputStream, today: Long = StatusRules.today()) {
        val doc = PdfDocument()
        val groups = data.groups.filter { it.id in groupIds && !it.archived }.sortedBy { it.position }
        val tasksByGroup = data.tasks.filter { !it.archived }.groupBy { it.groupId }
        val annByTask = data.annotations.groupBy { it.taskId }

        data class Line(val isGroup: Boolean, val text: String, val color: Int, val task: com.gantt.personal.data.db.TaskEntity?)

        val lines = ArrayList<Line>()
        for (g in groups) {
            val ts = tasksByGroup[g.id].orEmpty().sortedBy { it.position }.filter { it.endDay >= from && it.startDay <= to }
            if (ts.isEmpty()) continue
            lines += Line(true, g.name, g.color.toInt(), null)
            ts.forEach { lines += Line(false, it.title, (it.color ?: g.color).toInt(), it) }
        }

        val days = (to - from + 1).coerceAtLeast(1)
        val chartW = W - 2 * M - LABEL_W
        val ppd = chartW / days
        fun x(day: Double) = (M + LABEL_W + (day - from) * ppd).toFloat()

        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); color = 0xFF0F172A.toInt() }
        val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 7.5f; color = 0xFF64748B.toInt() }
        val label = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8f; color = 0xFF0F172A.toInt() }
        val groupPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); color = 0xFF0F172A.toInt() }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        val bodyTop = M + 26f + HEADER_H
        val perPage = mutableListOf<List<Line>>()
        var cur = ArrayList<Line>()
        var y = bodyTop
        for (l in lines) {
            val h = if (l.isGroup) GROUP_H else ROW_H
            if (y + h > H - M - 12f) { perPage += cur; cur = ArrayList(); y = bodyTop }
            cur += l; y += h
        }
        if (cur.isNotEmpty() || perPage.isEmpty()) perPage += cur

        val unitTop = if (days > 800) null else if (days > 120) AxisUnit.YEAR else AxisUnit.MONTH
        val unitBottom = when {
            days > 800 -> AxisUnit.YEAR
            days > 120 -> AxisUnit.MONTH
            days > 40 -> AxisUnit.WEEK
            else -> AxisUnit.DAY
        }

        perPage.forEachIndexed { pi, pageLines ->
            val page = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), pi + 1).create())
            val c: Canvas = page.canvas
            c.drawText("Gantt — ${Dates.full(from)} au ${Dates.full(to)}", M, M + 10f, title)
            c.drawText("Exporté le ${Dates.full(today)} · page ${pi + 1}/${perPage.size}", W - M - 170f, M + 10f, small)

            // En-tête temporel
            val hTop = M + 22f
            fill.color = 0xFFF1F5F9.toInt()
            c.drawRect(M, hTop, W - M, hTop + HEADER_H, fill)
            stroke.color = 0xFFDDE3EC.toInt(); stroke.strokeWidth = 0.5f; stroke.pathEffect = null
            unitTop?.let { u ->
                for (t in TimeAxis.ticks(u, from, to, ppd)) {
                    val x0 = x(t.startDay.toDouble()).coerceAtLeast(M + LABEL_W)
                    c.drawLine(x0, hTop, x0, H - M, stroke)
                    c.drawText(TimeAxis.label(u, t.startDay, 200f), x0 + 3f, hTop + 12f, groupPaint)
                }
            }
            for (t in TimeAxis.ticks(unitBottom, from, to, ppd)) {
                val x0 = x(t.startDay.toDouble())
                if (x0 < M + LABEL_W) continue
                c.drawLine(x0, hTop + 17f, x0, H - M, stroke)
                val w = x(t.endDay.toDouble()) - x0
                val txt = TextUtils.ellipsize(TimeAxis.label(unitBottom, t.startDay, w), small, w - 2f, TextUtils.TruncateAt.END).toString()
                c.drawText(txt, x0 + 2f, hTop + 29f, small)
            }

            var yy = bodyTop
            for (l in pageLines) {
                if (l.isGroup) {
                    fill.color = 0xFFF4F6FB.toInt()
                    c.drawRect(M, yy, W - M, yy + GROUP_H, fill)
                    fill.color = l.color
                    c.drawCircle(M + 6f, yy + GROUP_H / 2, 3f, fill)
                    val txt = TextUtils.ellipsize(l.text, groupPaint, LABEL_W - 18f, TextUtils.TruncateAt.END).toString()
                    c.drawText(txt, M + 14f, yy + GROUP_H / 2 + 3f, groupPaint)
                    yy += GROUP_H
                } else {
                    val t = l.task!!
                    val txt = TextUtils.ellipsize(t.title, label, LABEL_W - 40f, TextUtils.TruncateAt.END).toString()
                    c.drawText(txt, M + 14f, yy + ROW_H / 2 + 3f, label)
                    c.drawText("${t.progress} %", M + LABEL_W - 26f, yy + ROW_H / 2 + 3f, small)
                    val x0 = x(t.startDay.toDouble()).coerceAtLeast(M + LABEL_W)
                    val x1 = x((t.endDay + 1).toDouble()).coerceAtMost(W - M)
                    val r = RectF(x0, yy + 5f, maxOf(x1, x0 + 2f), yy + ROW_H - 5f)
                    val status = StatusRules.timeStatus(t.startDay, t.endDay, t.progress, today)
                    if (t.startDay == t.endDay) {
                        fill.color = l.color
                        val cx = (x0 + x1) / 2; val cy = r.centerY(); val s = 5f
                        val p = android.graphics.Path().apply { moveTo(cx, cy - s); lineTo(cx + s, cy); lineTo(cx, cy + s); lineTo(cx - s, cy); close() }
                        c.drawPath(p, fill)
                    } else {
                        fill.color = (l.color and 0x00FFFFFF) or 0x40000000
                        c.drawRoundRect(r, 3f, 3f, fill)
                        fill.color = l.color
                        val fr = RectF(r.left, r.top, r.left + r.width() * t.progress / 100f, r.bottom)
                        c.save(); c.clipRect(fr); c.drawRoundRect(r, 3f, 3f, fill); c.restore()
                        if (status == TimeStatus.LATE) {
                            stroke.color = 0xFFDC4A4A.toInt(); stroke.strokeWidth = 0.9f
                            c.drawRoundRect(r, 3f, 3f, stroke)
                            stroke.color = 0xFFDDE3EC.toInt(); stroke.strokeWidth = 0.5f
                        }
                    }
                    // Marqueurs d'annotations
                    fill.color = 0xFF1E293B.toInt()
                    annByTask[t.id].orEmpty().filter { it.day in from..to }.forEach { a ->
                        c.drawCircle(x(a.day + 0.5), r.top, 1.8f, fill)
                    }
                    yy += ROW_H
                }
            }
            // Aujourd'hui
            if (today in from..to) {
                stroke.color = 0xFF6366F1.toInt(); stroke.strokeWidth = 1f; stroke.pathEffect = DashPathEffect(floatArrayOf(3f, 2f), 0f)
                val tx = x(today + 0.5)
                c.drawLine(tx, hTop, tx, H - M, stroke)
                stroke.pathEffect = null
            }
            doc.finishPage(page)
        }
        doc.writeTo(out)
        doc.close()
    }

    fun defaultRange(data: FullData): Pair<Long, Long> {
        val ts = data.tasks.filter { !it.archived }
        if (ts.isEmpty()) {
            val t = LocalDate.now()
            return t.withDayOfMonth(1).toEpochDay() to t.plusMonths(6).toEpochDay()
        }
        return ts.minOf { it.startDay } to ts.maxOf { it.endDay }
    }
}
