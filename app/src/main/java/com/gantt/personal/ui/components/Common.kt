package com.gantt.personal.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gantt.personal.data.db.TaskEntity
import com.gantt.personal.domain.AnnotationType
import com.gantt.personal.domain.StatusRules
import com.gantt.personal.domain.TimeStatus
import com.gantt.personal.ui.theme.GanttColors
import com.gantt.personal.ui.theme.LocalGanttColors
import com.gantt.personal.ui.theme.LocalReduceMotion
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Libellé et couleur du statut affiché d'une tâche. */
data class StatusLook(val label: String, val color: Color)

fun statusLook(t: TaskEntity, c: GanttColors, today: Long = StatusRules.today()): StatusLook {
    val st = StatusRules.timeStatus(t.startDay, t.endDay, t.progress, today)
    return when (st) {
        TimeStatus.DONE -> StatusLook("Terminée", c.done)
        TimeStatus.LATE -> StatusLook("En retard", c.late)
        TimeStatus.UPCOMING -> StatusLook("À venir", c.upcoming)
        TimeStatus.IN_PROGRESS -> if (t.progress == 0) StatusLook("Non démarrée", c.upcoming) else StatusLook("En cours", c.inProgress)
    }
}

@Composable
fun StatusPill(label: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

/** Petite barre d'avancement animée. */
@Composable
fun MiniProgress(progress: Int, color: Color, modifier: Modifier = Modifier, height: Dp = 5.dp) {
    val reduce = LocalReduceMotion.current
    val anim by animateFloatAsState(progress / 100f, if (reduce) tween(0) else tween(500), label = "progress")
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.18f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(anim.coerceIn(0f, 1f))
                .height(height)
                .clip(RoundedCornerShape(50))
                .background(color),
        )
    }
}

fun annotationIcon(type: AnnotationType?): ImageVector = when (type) {
    AnnotationType.MEETING_PERSON -> Icons.Outlined.Handshake
    AnnotationType.MEETING -> Icons.Outlined.Groups
    AnnotationType.CALL -> Icons.Outlined.Call
    AnnotationType.EMAIL -> Icons.Outlined.Mail
    AnnotationType.FIELD_VISIT -> Icons.Outlined.Landscape
    AnnotationType.DOCUMENT -> Icons.Outlined.Description
    AnnotationType.DECISION -> Icons.Outlined.Gavel
    AnnotationType.WARNING -> Icons.Outlined.PriorityHigh
    AnnotationType.OTHER -> Icons.Outlined.StickyNote2
    null -> Icons.Outlined.Assignment
}

@Composable
fun AnnotationTypeIcon(type: AnnotationType?, modifier: Modifier = Modifier, size: Dp = 30.dp) {
    val c = LocalGanttColors.current
    val tint = if (type == AnnotationType.WARNING) c.warning else MaterialTheme.colorScheme.primary
    Box(
        modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(annotationIcon(type), contentDescription = type?.label, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

/** Sélecteur de date Material 3 (dates calendaires, sans fuseau horaire). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPickerDialog(initialDay: Long, onDismiss: () -> Unit, onPicked: (Long) -> Unit, title: String? = null) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = LocalDate.ofEpochDay(initialDay).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { ms ->
                    onPicked(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay())
                }
                onDismiss()
            }) { Text("Valider") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    ) {
        DatePicker(
            state = state,
            title = title?.let { { Text(it, modifier = Modifier.padding(start = 24.dp, top = 16.dp), style = MaterialTheme.typography.labelLarge) } },
            showModeToggle = true,
        )
    }
}

/** Pastilles de couleur (palette prédéfinie) + nuance personnalisée. */
@Composable
fun ColorPalettePicker(
    selected: Long?,
    colors: List<Long>,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
    allowCustom: Boolean = true,
) {
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            colors.take(5).forEach { ColorDot(it, it == selected) { onSelect(it) } }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            colors.drop(5).forEach { ColorDot(it, it == selected) { onSelect(it) } }
        }
        if (allowCustom) {
            Spacer(Modifier.height(12.dp))
            Text("Nuance personnalisée", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV((selected ?: colors.first()).toInt(), hsv)
            Slider(
                value = hsv[0],
                onValueChange = { h -> onSelect(android.graphics.Color.HSVToColor(floatArrayOf(h, 0.62f, 0.82f)).toLong() and 0xFFFFFFFFL) },
                valueRange = 0f..359f,
                colors = SliderDefaults.colors(thumbColor = Color(selected ?: colors.first()), activeTrackColor = Color(selected ?: colors.first())),
            )
        }
    }
}

@Composable
private fun ColorDot(color: Long, selected: Boolean, onClick: () -> Unit) {
    val ring = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .then(if (selected) Modifier.border(2.dp, ring, CircleShape) else Modifier)
            .clickable(onClick = onClick)
            .padding(4.dp)
            .clip(CircleShape)
            .background(Color(color)),
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 18.dp, bottom = 8.dp),
    )
}
