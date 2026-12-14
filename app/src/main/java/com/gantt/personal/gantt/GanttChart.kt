package com.gantt.personal.gantt

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.domain.Dates
import com.gantt.personal.domain.StatusRules
import com.gantt.personal.domain.TimeStatus
import com.gantt.personal.ui.theme.GanttColors
import com.gantt.personal.ui.theme.Inter
import com.gantt.personal.ui.theme.LocalGanttColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

@Immutable
data class GanttCallbacks(
    val onTaskTap: (taskId: Long) -> Unit = {},
    val onTaskLongPress: (taskId: Long, at: Offset) -> Unit = { _, _ -> },
    val onGroupTap: (groupId: Long) -> Unit = {},
    val onGroupLongPress: (groupId: Long, at: Offset) -> Unit = { _, _ -> },
    val onAnnotationsTap: (taskId: Long, items: List<AnnotationEntity>, at: Offset) -> Unit = { _, _, _ -> },
    val onTaskDatesChanged: (taskId: Long, start: Long, end: Long) -> Unit = { _, _, _ -> },
)

/** Dimensions du diagramme (en dp). */
object GanttDims {
    val Header = 50.dp
    val HeaderTop = 22.dp
    val GroupRow = 44.dp
    val TaskRow = 48.dp
    val Bar = 20.dp
    val BarRadius = 6.dp
    val Marker = 4.5.dp
    val MarkerHit = 16.dp
    val Handle = 18.dp
}

private enum class DragKind { MOVE, START, END }

private data class DragPreview(val taskId: Long, val start: Long, val end: Long)

private class GestureHolder {
    var flingJob: Job? = null
}

/**
 * Diagramme de Gantt interactif dessiné sur Canvas.
 *
 * La colonne des intitulés et la frise sont dessinées dans le même Canvas, à partir des mêmes
 * lignes calculées : elles sont donc toujours parfaitement synchronisées. Seules les lignes
 * visibles sont dessinées (virtualisation), ce qui garde le rendu fluide avec des centaines de
 * tâches.
 */
@Composable
fun GanttChart(
    layout: GanttLayoutResult,
    viewport: GanttViewport,
    labelWidth: Dp,
    editMode: Boolean,
    selectedTaskId: Long?,
    progressOf: (taskId: Long, actual: Int) -> Float,
    appear: Float,
    callbacks: GanttCallbacks,
    modifier: Modifier = Modifier,
    today: Long = StatusRules.today(),
) {
    val colors = LocalGanttColors.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer(cacheSize = 400)
    val scope = rememberCoroutineScope()
    val holder = remember { GestureHolder() }
    var dragPreview by remember { mutableStateOf<DragPreview?>(null) }
    val currentLayout by rememberUpdatedState(layout)
    val currentCallbacks by rememberUpdatedState(callbacks)
    val currentEditMode by rememberUpdatedState(editMode)

    val labelW = with(density) { labelWidth.toPx() }
    val headerH = with(density) { GanttDims.Header.toPx() }
    val styles = remember(colors) { ChartStyles(colors) }

    fun contentY(y: Float) = y - headerH + viewport.scrollY
    fun xOfDay(day: Double): Float = labelW + ((day - viewport.startDay) * viewport.ppdPx).toFloat()

    /** Marqueurs d'une ligne (avec regroupement selon la densité courante). */
    fun clustersOf(row: GanttRow.Task): List<MarkerClustering.Cluster> {
        val minD = with(density) { 14.dp.toPx() }
        return MarkerClustering.cluster(row.annotations, { a -> xOfDay(a.day + 0.5) }, minD)
    }

    fun barRect(row: GanttRow.Task, start: Long, end: Long, rowTopScreen: Float): Rect {
        val barH = with(density) { GanttDims.Bar.toPx() } * row.alpha
        val x0 = xOfDay(start.toDouble())
        val x1 = max(xOfDay((end + 1).toDouble()), x0 + with(density) { 3.dp.toPx() })
        val cy = rowTopScreen + row.height * 0.58f
        return Rect(x0, cy - barH / 2, x1, cy + barH / 2)
    }

    Canvas(
        modifier = modifier
            .semantics { contentDescription = "Diagramme de Gantt" }
            // ---------------------------------------------------------------- Défilement / zoom / édition
            .pointerInput(viewport, labelW, headerH) {
                val decay = splineBasedDecay<Float>(this)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    holder.flingJob?.cancel()
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var mode = 0 // 0 indéterminé, 1 défilement, 2 zoom, 3 glisser une barre
                    var lockH = false
                    var lockV = false
                    var accumulated = Offset.Zero
                    val slop = viewConfiguration.touchSlop

                    // Mode édition : la barre touchée peut être déplacée ou redimensionnée.
                    var dragTask: GanttRow.Task? = null
                    var dragKind = DragKind.MOVE
                    var dragDx = 0f
                    if (currentEditMode && down.position.x > labelW && down.position.y > headerH) {
                        val row = currentLayout.rowAt(contentY(down.position.y)) as? GanttRow.Task
                        if (row != null) {
                            val top = row.top - viewport.scrollY + headerH
                            val r = barRect(row, row.task.startDay, row.task.endDay, top)
                            val handle = GanttDims.Handle.toPx()
                            val hit = Rect(r.left - handle, top, r.right + handle, top + row.height)
                            if (hit.contains(down.position)) {
                                dragTask = row
                                dragKind = when {
                                    r.width > handle * 2.2f && abs(down.position.x - r.left) < handle -> DragKind.START
                                    r.width > handle * 2.2f && abs(down.position.x - r.right) < handle -> DragKind.END
                                    down.position.x < r.left -> DragKind.START
                                    down.position.x > r.right -> DragKind.END
                                    else -> DragKind.MOVE
                                }
                            }
                        }
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2 && mode != 3) {
                            mode = 2
                            val zoom = event.calculateZoom()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val pan = event.calculatePan()
                            if (centroid != Offset.Unspecified) viewport.zoomAround(centroid.x - labelW, zoom)
                            viewport.panBy(pan.x, pan.y)
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        val ch: PointerInputChange = pressed.first()
                        tracker.addPosition(ch.uptimeMillis, ch.position)
                        val delta = ch.positionChange()
                        if (mode == 0) {
                            accumulated += delta
                            if (accumulated.getDistance() > slop) {
                                if (dragTask != null) {
                                    mode = 3
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                } else {
                                    mode = 1
                                    // Verrouillage d'axe : évite les conflits horizontal / vertical.
                                    val ax = abs(accumulated.x)
                                    val ay = abs(accumulated.y)
                                    lockH = ax > ay * 1.7f
                                    lockV = ay > ax * 1.7f
                                }
                            }
                        }
                        when (mode) {
                            1, 2 -> {
                                viewport.panBy(if (lockV) 0f else delta.x, if (lockH) 0f else delta.y)
                                ch.consume()
                            }
                            3 -> {
                                val row = dragTask!!
                                dragDx += delta.x
                                val days = (dragDx / viewport.ppdPx).roundToLong()
                                val t = row.task
                                val p = when (dragKind) {
                                    DragKind.MOVE -> DragPreview(t.id, t.startDay + days, t.endDay + days)
                                    DragKind.START -> DragPreview(t.id, min(t.startDay + days, t.endDay), t.endDay)
                                    DragKind.END -> DragPreview(t.id, t.startDay, max(t.endDay + days, t.startDay))
                                }
                                if (p != dragPreview) {
                                    if (dragPreview != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    dragPreview = p
                                }
                                ch.consume()
                            }
                        }
                    }

                    if (mode == 3) {
                        val p = dragPreview
                        val t = dragTask?.task
                        if (p != null && t != null && (p.start != t.startDay || p.end != t.endDay)) {
                            currentCallbacks.onTaskDatesChanged(p.taskId, p.start, p.end)
                        }
                        // L'aperçu est conservé jusqu'à la mise à jour des données pour éviter un saut visuel.
                        scope.launch {
                            kotlinx.coroutines.delay(250)
                            dragPreview = null
                        }
                    } else if (mode == 1) {
                        val v = tracker.calculateVelocity()
                        val maxV = 9000f
                        val vx = if (lockV) 0f else v.x.coerceIn(-maxV, maxV) * 0.85f
                        val vy = if (lockH) 0f else v.y.coerceIn(-maxV, maxV) * 0.85f
                        if (abs(vx) > 60f || abs(vy) > 60f) {
                            holder.flingJob = scope.launch {
                                coroutineScope {
                                    if (abs(vx) > 60f) launch {
                                        var last = 0f
                                        AnimationState(0f, vx).animateDecay(decay) {
                                            viewport.panBy(value - last, 0f); last = value
                                        }
                                    }
                                    if (abs(vy) > 60f) launch {
                                        var last = 0f
                                        AnimationState(0f, vy).animateDecay(decay) {
                                            viewport.panBy(0f, value - last); last = value
                                            if (viewport.scrollY <= 0f || viewport.scrollY >= viewport.maxScrollY) cancelAnimation()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // ---------------------------------------------------------------- Appuis
            .pointerInput(viewport, labelW, headerH) {
                fun hit(pos: Offset, long: Boolean) {
                    if (pos.y < headerH) return
                    val row = currentLayout.rowAt(contentY(pos.y)) ?: return
                    when (row) {
                        is GanttRow.Group -> if (long) currentCallbacks.onGroupLongPress(row.group.id, pos) else currentCallbacks.onGroupTap(row.group.id)
                        is GanttRow.Task -> {
                            if (pos.x > labelW && !long) {
                                val top = row.top - viewport.scrollY + headerH
                                val r = barRect(row, row.task.startDay, row.task.endDay, top)
                                val my = r.top - 5.dp.toPx()
                                val hitR = GanttDims.MarkerHit.toPx()
                                val c = clustersOf(row).minByOrNull { abs(it.x - pos.x) }
                                if (c != null && abs(c.x - pos.x) < hitR && abs(my - pos.y) < hitR * 1.1f) {
                                    currentCallbacks.onAnnotationsTap(row.task.id, c.items, Offset(c.x, my))
                                    return
                                }
                            }
                            if (long) currentCallbacks.onTaskLongPress(row.task.id, pos) else currentCallbacks.onTaskTap(row.task.id)
                        }
                    }
                }
                detectTapGestures(
                    onTap = { hit(it, false) },
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        hit(it, true)
                    },
                )
            },
    ) {
        // ------------------------------------------------------------------ Mesures
        viewport.density = density.density
        viewport.timelineWidthPx = size.width - labelW
        viewport.maxScrollY = max(0f, layout.contentHeight + 96.dp.toPx() - (size.height - headerH))
        if (viewport.scrollY > viewport.maxScrollY) viewport.scrollY = viewport.maxScrollY

        val ppd = viewport.ppdPx
        val ppdDp = viewport.ppdDp
        val start = viewport.startDay
        val visFrom = floor(start).toLong() - 1
        val visTo = ceil(start + (size.width - labelW) / ppd).toLong() + 1
        val scrollY = viewport.scrollY

        drawRect(colors.canvas)

        // ------------------------------------------------------------------ Frise (zone droite)
        clipRect(left = labelW, top = headerH) {
            // Week-ends (échelle journalière et hebdomadaire)
            if (ppdDp >= 5f) {
                var d = visFrom
                while (d <= visTo) {
                    val dow = LocalDate.ofEpochDay(d).dayOfWeek
                    if (dow == DayOfWeek.SATURDAY) {
                        drawRect(colors.weekend, Offset(xOfDay(d.toDouble()), headerH), Size(ppd * 2, size.height - headerH))
                        d += 7
                    } else {
                        d += ((DayOfWeek.SATURDAY.value - dow.value + 7) % 7).coerceAtLeast(1)
                    }
                }
            }
            // Lignes de fond des groupes
            val first = layout.firstIndexFrom(scrollY)
            var i = first
            while (i < layout.rows.size) {
                val row = layout.rows[i]
                val top = row.top - scrollY + headerH
                if (top > size.height) break
                if (row is GanttRow.Group) drawRect(colors.groupRow, Offset(labelW, top), Size(size.width - labelW, row.height))
                i++
            }
            // Grille verticale
            val spec = TimeAxis.headerFor(ppdDp)
            for (t in TimeAxis.ticks(spec.bottom, visFrom, visTo, ppdDp)) {
                val x = xOfDay(t.startDay.toDouble())
                drawLine(if (t.strong) colors.gridLineStrong else colors.gridLine, Offset(x, headerH), Offset(x, size.height), 1f)
            }
            spec.top?.let { u ->
                for (t in TimeAxis.ticks(u, visFrom, visTo, ppdDp)) {
                    val x = xOfDay(t.startDay.toDouble())
                    drawLine(colors.gridLineStrong, Offset(x, headerH), Offset(x, size.height), 1.4f)
                }
            }
            // Lignes visibles
            i = first
            while (i < layout.rows.size) {
                val row = layout.rows[i]
                val top = row.top - scrollY + headerH
                if (top > size.height) break
                when (row) {
                    is GanttRow.Group -> drawGroupSummary(row, top, ::xOfDay, styles, measurer, appear)
                    is GanttRow.Task -> {
                        val p = dragPreview?.takeIf { it.taskId == row.task.id }
                        val s = p?.start ?: row.task.startDay
                        val e = p?.end ?: row.task.endDay
                        if (row.task.id == selectedTaskId || p != null) {
                            drawRect(colors.selection, Offset(labelW, top), Size(size.width - labelW, row.height))
                        }
                        val rect = barRect(row, s, e, top)
                        drawTaskBar(row, rect, s, e, today, ::xOfDay, styles, measurer, progressOf(row.task.id, row.task.progress), appear, editMode)
                        if (row.annotations.isNotEmpty() && row.alpha > 0.5f) {
                            drawMarkers(clustersOf(row), rect.top - 5.dp.toPx(), styles, measurer, appear * row.alpha)
                        }
                        if (p != null) drawDragLabel(rect, s, e, styles, measurer)
                    }
                }
                i++
            }
            // Ligne du jour
            val tx = xOfDay(today + 0.5)
            if (tx in labelW..size.width) {
                drawLine(colors.today.copy(alpha = 0.85f), Offset(tx, headerH), Offset(tx, size.height), 1.5.dp.toPx())
            }
        }

        // ------------------------------------------------------------------ Colonne des intitulés
        clipRect(right = labelW, top = headerH) {
            drawRect(colors.labelColumn, Offset(0f, headerH), Size(labelW, size.height - headerH))
            var i = layout.firstIndexFrom(scrollY)
            while (i < layout.rows.size) {
                val row = layout.rows[i]
                val top = row.top - scrollY + headerH
                if (top > size.height) break
                when (row) {
                    is GanttRow.Group -> drawGroupLabel(row, top, labelW, styles, measurer)
                    is GanttRow.Task -> drawTaskLabel(row, top, labelW, today, row.task.id == selectedTaskId, styles, measurer)
                }
                i++
            }
        }
        // Séparateur et ombre discrète de la colonne fixe
        drawRect(
            androidx.compose.ui.graphics.Brush.horizontalGradient(
                listOf(Color.Black.copy(alpha = if (colors.isDark) 0.25f else 0.05f), Color.Transparent),
                startX = labelW, endX = labelW + 6.dp.toPx(),
            ),
            Offset(labelW, headerH), Size(6.dp.toPx(), size.height - headerH),
        )
        drawLine(colors.gridLineStrong, Offset(labelW, 0f), Offset(labelW, size.height), 1f)

        // ------------------------------------------------------------------ En-tête temporel (fixe)
        drawHeader(labelW, headerH, visFrom, visTo, ppdDp, today, ::xOfDay, styles, measurer, viewport)
    }
}

// ============================================================================ Styles

private class ChartStyles(val c: GanttColors) {
    val title = TextStyle(fontFamily = Inter, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = c.textPrimary)
    val sub = TextStyle(fontFamily = Inter, fontSize = 11.sp, fontWeight = FontWeight.Normal, color = c.textSecondary)
    val group = TextStyle(fontFamily = Inter, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
    val groupCount = TextStyle(fontFamily = Inter, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = c.textSecondary)
    val headerTop = TextStyle(fontFamily = Inter, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = c.headerText)
    val headerBottom = TextStyle(fontFamily = Inter, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = c.headerSubText)
    val barText = TextStyle(fontFamily = Inter, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
    val marker = TextStyle(fontFamily = Inter, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
    val pill = TextStyle(fontFamily = Inter, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
}

private fun DrawScope.measure(
    m: androidx.compose.ui.text.TextMeasurer,
    text: String,
    style: TextStyle,
    maxWidth: Float,
): TextLayoutResult = m.measure(
    text, style, overflow = TextOverflow.Ellipsis, softWrap = false, maxLines = 1,
    constraints = Constraints(maxWidth = max(1, maxWidth.toInt())),
)

// ============================================================================ Barres

private fun DrawScope.drawTaskBar(
    row: GanttRow.Task,
    rect: Rect,
    start: Long,
    end: Long,
    today: Long,
    xOfDay: (Double) -> Float,
    s: ChartStyles,
    m: androidx.compose.ui.text.TextMeasurer,
    progressValue: Float,
    appear: Float,
    editMode: Boolean,
) {
    val c = s.c
    val t = row.task
    val base = Color(t.color ?: row.color)
    val alpha = row.alpha
    val status = StatusRules.timeStatus(start, end, t.progress, today)
    val radius = CornerRadius(GanttDims.BarRadius.toPx() * alpha)

    if (start == end && rect.width < 26.dp.toPx()) {
        // Jalon / événement ponctuel : losange.
        val cx = rect.center.x
        val cy = rect.center.y
        val r = 8.dp.toPx() * alpha * (0.6f + 0.4f * appear)
        val path = Path().apply {
            moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close()
        }
        val done = t.progress >= 100
        drawPath(path, if (done) base else base.copy(alpha = 0.25f * alpha))
        drawPath(path, base.copy(alpha = alpha), style = Stroke(1.6.dp.toPx()))
        if (status == TimeStatus.LATE) drawLateTail(rect.copy(left = cx, right = cx + r), today, xOfDay, c)
        if (done) drawCheck(Offset(cx + r + 9.dp.toPx(), cy), 6.dp.toPx(), c.done, c)
        return
    }

    val visibleW = rect.width * appear
    val r = Rect(rect.left, rect.top, rect.left + visibleW, rect.bottom)
    val track = base.copy(alpha = (if (c.isDark) 0.30f else 0.22f) * alpha)
    drawRoundRect(track, r.topLeft, r.size, radius)

    // Partie remplie = avancement réel (et non le temps écoulé).
    val pct = (progressValue / 100f).coerceIn(0f, 1f)
    if (pct > 0f) {
        val fillColor = if (status == TimeStatus.DONE) lerp(base, c.done, 0.0f) else base
        val clip = Path().apply { addRoundRect(RoundRect(r, radius)) }
        clipPath(clip) {
            drawRect(fillColor.copy(alpha = alpha), r.topLeft, Size(r.width * pct, r.height))
        }
    }

    // Retard : contour discret + trait jusqu'à aujourd'hui (sans rougir toute l'interface).
    if (status == TimeStatus.LATE) {
        drawRoundRect(c.late.copy(alpha = 0.9f * alpha), r.topLeft, r.size, radius, style = Stroke(1.4.dp.toPx()))
        drawLateTail(r, today, xOfDay, c)
    }
    // En attente / bloquée : contour pointillé ambre.
    if (t.blocked) {
        drawRoundRect(
            c.blocked.copy(alpha = alpha), Offset(r.left - 2.dp.toPx(), r.top - 2.dp.toPx()),
            Size(r.width + 4.dp.toPx(), r.height + 4.dp.toPx()), CornerRadius(radius.x + 2.dp.toPx()),
            style = Stroke(1.3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))),
        )
    }

    // Pourcentage si la place le permet.
    if (alpha > 0.6f && appear > 0.9f) {
        val label = "${t.progress} %"
        val tl = measure(m, label, s.barText, 80.dp.toPx())
        val pad = 6.dp.toPx()
        val ty = r.center.y - tl.size.height / 2
        if (r.width >= tl.size.width + pad * 2 + 4.dp.toPx()) {
            val tx = r.left + pad
            val onFill = r.width * pct > tl.size.width + pad
            drawText(tl, color = if (onFill) Color.White else lerp(base, c.textPrimary, 0.35f), topLeft = Offset(tx, ty))
        } else if (status != TimeStatus.DONE) {
            drawText(tl, color = c.textSecondary, topLeft = Offset(r.right + 5.dp.toPx(), ty))
        }
    }

    // Terminée : coche discrète.
    if (status == TimeStatus.DONE) drawCheck(Offset(r.right + 10.dp.toPx(), r.center.y), 6.5.dp.toPx(), c.done, c)

    // Poignées visibles en mode édition.
    if (editMode && alpha > 0.9f) {
        val hw = 3.dp.toPx()
        val hh = r.height * 0.55f
        listOf(r.left + 4.dp.toPx(), r.right - 4.dp.toPx() - hw).forEach { hx ->
            drawRoundRect(Color.White.copy(alpha = 0.9f), Offset(hx, r.center.y - hh / 2), Size(hw, hh), CornerRadius(hw))
        }
        drawRoundRect(base, r.topLeft, r.size, radius, style = Stroke(1.dp.toPx()))
    }
}

private fun DrawScope.drawLateTail(r: Rect, today: Long, xOfDay: (Double) -> Float, c: GanttColors) {
    val tx = xOfDay(today + 0.5)
    if (tx > r.right + 2f) {
        drawLine(
            c.late.copy(alpha = 0.55f), Offset(r.right + 2.dp.toPx(), r.center.y), Offset(tx, r.center.y), 1.5.dp.toPx(),
            cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
        )
    }
}

private fun DrawScope.drawCheck(center: Offset, radius: Float, color: Color, c: GanttColors) {
    drawCircle(color, radius, center)
    val p = Path().apply {
        moveTo(center.x - radius * 0.45f, center.y + radius * 0.02f)
        lineTo(center.x - radius * 0.1f, center.y + radius * 0.38f)
        lineTo(center.x + radius * 0.5f, center.y - radius * 0.32f)
    }
    drawPath(p, if (c.isDark) c.canvas else Color.White, style = Stroke(radius * 0.28f, cap = StrokeCap.Round))
}

private fun DrawScope.drawGroupSummary(
    row: GanttRow.Group,
    top: Float,
    xOfDay: (Double) -> Float,
    s: ChartStyles,
    m: androidx.compose.ui.text.TextMeasurer,
    appear: Float,
) {
    val from = row.spanStart ?: return
    val to = row.spanEnd ?: return
    val base = Color(row.group.color)
    val collapsed = 1f - row.expansion
    val h = (5.dp.toPx() + 9.dp.toPx() * collapsed)
    val x0 = xOfDay(from.toDouble())
    val x1 = xOfDay((to + 1).toDouble())
    val w = (x1 - x0) * appear
    val cy = top + row.height / 2
    val r = Rect(x0, cy - h / 2, x0 + w, cy + h / 2)
    val radius = CornerRadius(h / 2)
    drawRoundRect(base.copy(alpha = 0.22f), r.topLeft, r.size, radius)
    val clip = Path().apply { addRoundRect(RoundRect(r, radius)) }
    clipPath(clip) { drawRect(base.copy(alpha = 0.55f + 0.3f * collapsed), r.topLeft, Size(r.width * row.avgProgress / 100f, r.height)) }
    if (collapsed > 0.8f && r.width > 60.dp.toPx()) {
        val tl = measure(m, "${row.avgProgress} %", s.groupCount, 60.dp.toPx())
        drawText(tl, color = s.c.textSecondary, topLeft = Offset(r.right + 6.dp.toPx(), cy - tl.size.height / 2))
    }
}

private fun DrawScope.drawMarkers(
    clusters: List<MarkerClustering.Cluster>,
    y: Float,
    s: ChartStyles,
    m: androidx.compose.ui.text.TextMeasurer,
    alpha: Float,
) {
    val c = s.c
    val markerColor = if (c.isDark) Color(0xFFE2E8F0) else Color(0xFF1E293B)
    for (cl in clusters) {
        val center = Offset(cl.x, y)
        if (cl.items.size == 1) {
            val r = GanttDims.Marker.toPx()
            drawCircle(c.markerRing.copy(alpha = alpha), r + 1.8.dp.toPx(), center)
            drawCircle(markerColor.copy(alpha = alpha), r, center)
        } else {
            val tl = measure(m, cl.items.size.toString(), s.marker.copy(color = if (c.isDark) c.canvas else Color.White), 40.dp.toPx())
            val r = max(7.dp.toPx(), tl.size.width / 2f + 4.dp.toPx())
            drawCircle(c.markerRing.copy(alpha = alpha), r + 1.8.dp.toPx(), center)
            drawCircle(markerColor.copy(alpha = alpha), r, center)
            drawText(tl, topLeft = Offset(center.x - tl.size.width / 2f, center.y - tl.size.height / 2f), alpha = alpha)
        }
    }
}

private fun DrawScope.drawDragLabel(r: Rect, start: Long, end: Long, s: ChartStyles, m: androidx.compose.ui.text.TextMeasurer) {
    val text = if (start == end) Dates.short(start) else "${Dates.compact(start)} → ${Dates.compact(end)} · ${end - start + 1} j"
    val tl = measure(m, text, s.pill, 260.dp.toPx())
    val pad = 6.dp.toPx()
    val w = tl.size.width + pad * 2
    val h = tl.size.height + pad
    val x = (r.center.x - w / 2).coerceAtLeast(r.left - w / 2)
    val y = r.top - h - 8.dp.toPx()
    drawRoundRect(Color(0xFF1E293B), Offset(x, y), Size(w, h), CornerRadius(h / 2))
    drawText(tl, topLeft = Offset(x + pad, y + pad / 2))
}

// ============================================================================ Colonne des intitulés

private fun DrawScope.drawGroupLabel(
    row: GanttRow.Group,
    top: Float,
    labelW: Float,
    s: ChartStyles,
    m: androidx.compose.ui.text.TextMeasurer,
) {
    val c = s.c
    drawRect(c.groupRow, Offset(0f, top), Size(labelW, row.height))
    val cy = top + row.height / 2
    // Chevron (pivote avec l'animation de repli)
    val chevX = 14.dp.toPx()
    rotate(degrees = -90f * (1f - row.expansion), pivot = Offset(chevX, cy)) {
        val a = 3.5.dp.toPx()
        val p = Path().apply {
            moveTo(chevX - a, cy - a * 0.5f); lineTo(chevX, cy + a * 0.5f); lineTo(chevX + a, cy - a * 0.5f)
        }
        drawPath(p, c.textSecondary, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
    }
    drawCircle(Color(row.group.color), 4.5.dp.toPx(), Offset(28.dp.toPx(), cy))
    val count = measure(m, "${row.doneCount}/${row.taskCount}", s.groupCount, 60.dp.toPx())
    val nameMax = labelW - 40.dp.toPx() - count.size.width - 10.dp.toPx()
    val name = measure(m, row.group.name, s.group, nameMax)
    drawText(name, topLeft = Offset(38.dp.toPx(), cy - name.size.height / 2))
    drawText(count, topLeft = Offset(labelW - count.size.width - 10.dp.toPx(), cy - count.size.height / 2))
    drawLine(c.gridLineStrong, Offset(0f, top + row.height), Offset(labelW, top + row.height), 1f)
}

private fun DrawScope.drawTaskLabel(
    row: GanttRow.Task,
    top: Float,
    labelW: Float,
    today: Long,
    selected: Boolean,
    s: ChartStyles,
    m: androidx.compose.ui.text.TextMeasurer,
) {
    val c = s.c
    if (row.alpha < 0.15f) return
    if (selected) drawRect(c.selection, Offset(0f, top), Size(labelW, row.height))
    val t = row.task
    val left = 22.dp.toPx()
    // Liseré de couleur du groupe / de la tâche
    drawRoundRect(
        Color(t.color ?: row.color).copy(alpha = 0.85f * row.alpha), Offset(12.dp.toPx(), top + row.height * 0.22f),
        Size(2.5.dp.toPx(), row.height * 0.56f), CornerRadius(2.dp.toPx()),
    )
    val title = measure(m, t.title, s.title, labelW - left - 8.dp.toPx())
    val status = StatusRules.timeStatus(t.startDay, t.endDay, t.progress, today)
    val (stText, stColor) = when {
        t.blocked -> "En attente" to c.blocked
        status == TimeStatus.LATE -> "En retard" to c.late
        status == TimeStatus.DONE -> "Terminée" to c.done
        status == TimeStatus.UPCOMING -> "À venir" to c.upcoming
        t.progress == 0 -> "Non démarrée" to c.upcoming
        else -> "En cours" to c.inProgress
    }
    val sub = measure(m, "${t.progress} %  ·  $stText", s.sub.copy(color = stColor), labelW - left - 8.dp.toPx())
    val total = title.size.height + sub.size.height + 1.dp.toPx()
    val y0 = top + (row.height - total) / 2
    drawText(title, topLeft = Offset(left, y0), alpha = row.alpha)
    drawText(sub, topLeft = Offset(left, y0 + title.size.height + 1.dp.toPx()), alpha = row.alpha)
    drawLine(c.gridLine, Offset(left, top + row.height), Offset(labelW, top + row.height), 1f)
}

// ============================================================================ En-tête

private fun DrawScope.drawHeader(
    labelW: Float,
    headerH: Float,
    visFrom: Long,
    visTo: Long,
    ppdDp: Float,
    today: Long,
    xOfDay: (Double) -> Float,
    s: ChartStyles,
    m: androidx.compose.ui.text.TextMeasurer,
    viewport: GanttViewport,
) {
    val c = s.c
    val topH = GanttDims.HeaderTop.toPx()
    drawRect(c.header, Offset.Zero, Size(size.width, headerH))
    val spec = TimeAxis.headerFor(ppdDp)
    clipRect(left = labelW, bottom = headerH) {
        // Niveau supérieur : libellé collant au bord gauche tant que l'intervalle est visible.
        spec.top?.let { u ->
            for (t in TimeAxis.ticks(u, visFrom, visTo, ppdDp)) {
                val x0 = xOfDay(t.startDay.toDouble())
                val x1 = xOfDay(t.endDay.toDouble())
                val label = TimeAxis.label(u, t.startDay, (x1 - x0) / density)
                val tl = measure(m, label, s.headerTop, (x1 - x0 - 12.dp.toPx()).coerceAtLeast(1f))
                val tx = max(x0 + 8.dp.toPx(), labelW + 8.dp.toPx()).coerceAtMost(x1 - tl.size.width - 6.dp.toPx())
                if (x1 - x0 > 24.dp.toPx()) drawText(tl, topLeft = Offset(tx, (topH - tl.size.height) / 2 + 2.dp.toPx()))
                drawLine(c.gridLineStrong, Offset(x0, 4.dp.toPx()), Offset(x0, headerH), 1f)
            }
        }
        // Niveau inférieur
        val by = if (spec.top != null) topH else 0f
        val bh = headerH - by
        val isDay = spec.bottom == AxisUnit.DAY
        for (t in TimeAxis.ticks(spec.bottom, visFrom, visTo, ppdDp)) {
            val x0 = xOfDay(t.startDay.toDouble())
            val x1 = xOfDay(t.endDay.toDouble())
            val w = x1 - x0
            if (isDay) {
                val dow = LocalDate.ofEpochDay(t.startDay).dayOfWeek
                if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) drawRect(c.weekend, Offset(x0, by), Size(w, bh))
            }
            val style = if (spec.top == null) s.headerTop else s.headerBottom
            val tl = measure(m, t.label, style, (w - 4.dp.toPx()).coerceAtLeast(1f))
            if (w > 14.dp.toPx()) {
                val tx = if (isDay || w < 70.dp.toPx()) x0 + (w - tl.size.width) / 2 else x0 + 6.dp.toPx()
                drawText(tl, topLeft = Offset(tx, by + (bh - tl.size.height) / 2))
            }
            drawLine(c.gridLine, Offset(x0, by + bh * 0.35f), Offset(x0, headerH), 1f)
        }
        // Repère « aujourd'hui »
        val tx = xOfDay(today + 0.5)
        if (tx > labelW - 40.dp.toPx() && tx < size.width + 40.dp.toPx()) {
            if (isDay) {
                // Échelle journalière : le numéro du jour est mis en évidence.
                val x0 = xOfDay(today.toDouble())
                val w = viewport.ppdPx
                val tl = measure(m, TimeAxis.label(AxisUnit.DAY, today, w / density), s.pill, (w - 4.dp.toPx()).coerceAtLeast(1f))
                val h = tl.size.height + 6.dp.toPx()
                val pw = max(w - 6.dp.toPx(), tl.size.width + 8.dp.toPx())
                drawRoundRect(c.today, Offset(x0 + (w - pw) / 2, by + (bh - h) / 2), Size(pw, h), CornerRadius(h / 2))
                drawText(tl, topLeft = Offset(x0 + (w - tl.size.width) / 2, by + (bh - tl.size.height) / 2))
            } else {
                val r = 3.5.dp.toPx()
                drawCircle(c.today, r, Offset(tx, headerH - r - 3.dp.toPx()))
                val tl = measure(m, "Auj.", s.pill.copy(color = c.today), 60.dp.toPx())
                drawText(tl, topLeft = Offset(tx + r + 3.dp.toPx(), headerH - tl.size.height - 1.dp.toPx()))
            }
        }
    }
    // Case d'angle : mois/année au centre de la vue + échelle.
    drawRect(c.header, Offset.Zero, Size(labelW, headerH))
    val center = LocalDate.ofEpochDay(viewport.centerDay.toLong())
    val month = center.month.getDisplayName(java.time.format.TextStyle.FULL, Dates.FR).replaceFirstChar { it.titlecase(Dates.FR) }
    val t1 = measure(m, "$month ${center.year}", s.headerTop, labelW - 20.dp.toPx())
    val t2 = measure(m, "Échelle : ${viewport.scale.label.lowercase(Dates.FR)}", s.headerBottom, labelW - 20.dp.toPx())
    drawText(t1, topLeft = Offset(14.dp.toPx(), 7.dp.toPx()))
    drawText(t2, topLeft = Offset(14.dp.toPx(), 7.dp.toPx() + t1.size.height + 1.dp.toPx()))
    drawLine(c.gridLineStrong, Offset(0f, headerH), Offset(size.width, headerH), 1f)
}
