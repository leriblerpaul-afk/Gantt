package com.gantt.personal.ui.sheet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.data.db.EventKind
import com.gantt.personal.data.db.TaskEntity
import com.gantt.personal.data.db.TaskEventEntity
import com.gantt.personal.domain.AnnotationType
import com.gantt.personal.domain.Dates
import com.gantt.personal.domain.GroupPalette
import com.gantt.personal.domain.Priority
import com.gantt.personal.domain.StatusRules
import com.gantt.personal.ui.AnnotationTarget
import com.gantt.personal.ui.MainViewModel
import com.gantt.personal.ui.components.AnnotationTypeIcon
import com.gantt.personal.ui.components.ColorPalettePicker
import com.gantt.personal.ui.components.DayPickerDialog
import com.gantt.personal.ui.components.SectionTitle
import com.gantt.personal.ui.components.StatusPill
import com.gantt.personal.ui.components.statusLook
import com.gantt.personal.ui.theme.LocalGanttColors
import com.gantt.personal.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Fiche détaillée d'une tâche : panneau coulissant depuis le bas, extensible en plein écran. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskSheet(vm: MainViewModel, taskId: Long, onDismiss: () -> Unit) {
    val planning by vm.planning.collectAsState()
    val task = planning.taskById[taskId]
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    if (task == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        TaskSheetContent(vm, task, planning.annotationsByTask[taskId].orEmpty(), planning.eventsByTask[taskId].orEmpty())
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TaskSheetContent(
    vm: MainViewModel,
    task: TaskEntity,
    annotations: List<AnnotationEntity>,
    events: List<TaskEventEntity>,
) {
    val colors = LocalGanttColors.current
    val haptics = LocalHapticFeedback.current
    val focus = LocalFocusManager.current
    val planning by vm.planning.collectAsState()
    val group = planning.groupById[task.groupId]
    val latest by rememberUpdatedState(task)
    val baseColor = Color(task.color ?: group?.color ?: GroupPalette.colors[0])

    // Champs texte : état local, enregistrement automatique différé (et à la fermeture).
    var title by remember(task.id) { mutableStateOf(task.title) }
    var notes by remember(task.id) { mutableStateOf(task.notes) }
    var blockedReason by remember(task.id) { mutableStateOf(task.blockedReason) }
    fun flushText() {
        val t = latest
        if ((title.isNotBlank() && title.trim() != t.title) || notes != t.notes || blockedReason != t.blockedReason) {
            vm.updateTask(t.copy(title = title.trim().ifBlank { t.title }, notes = notes, blockedReason = blockedReason))
        }
    }
    LaunchedEffect(title, notes, blockedReason) {
        delay(700)
        flushText()
    }
    DisposableEffect(task.id) { onDispose { flushText() } }

    var menu by remember { mutableStateOf(false) }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    var pickReminder by remember { mutableStateOf(false) }
    var moveDialog by remember { mutableStateOf(false) }
    var groupMenu by remember { mutableStateOf(false) }
    var moreOptions by remember { mutableStateOf(task.priority != 0 || task.color != null || task.reminderDay != null) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
    ) {
        // ------------------------------------------------------------ En-tête
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Box {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { groupMenu = true }
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(Color(group?.color ?: 0xFF64748B)))
                        Spacer(Modifier.width(7.dp))
                        Text(
                            group?.name ?: "—", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DropdownMenu(groupMenu, onDismissRequest = { groupMenu = false }) {
                        planning.groups.filter { !it.archived }.forEach { g ->
                            DropdownMenuItem(
                                text = { Text(g.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(Color(g.color))) },
                                onClick = { groupMenu = false; if (g.id != task.groupId) vm.moveTaskToGroup(task.id, g.id) },
                            )
                        }
                    }
                }
                TextField(
                    value = title,
                    onValueChange = { title = it },
                    textStyle = MaterialTheme.typography.titleLarge,
                    placeholder = { Text("Intitulé de la tâche") },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), unfocusedIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); flushText() }),
                    modifier = Modifier.fillMaxWidth().offset(x = (-16).dp),
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Plus d'actions") }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Dupliquer") }, leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) }, onClick = { menu = false; vm.duplicateTask(task.id) })
                    DropdownMenuItem(text = { Text("Déplacer vers un autre groupe") }, leadingIcon = { Icon(Icons.Outlined.DriveFileMove, null) }, onClick = { menu = false; moveDialog = true })
                    DropdownMenuItem(text = { Text("Archiver") }, leadingIcon = { Icon(Icons.Outlined.Archive, null) }, onClick = { menu = false; vm.archiveTask(task.id, true) })
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Supprimer", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; vm.deleteTask(task.id) },
                    )
                }
            }
        }

        // ------------------------------------------------------------ Statut
        val look = statusLook(task, colors)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusPill(look.label, look.color)
            if (task.blocked) StatusPill("En attente", colors.blocked)
            if (task.completedDay != null) {
                StatusPill("Achevée le ${Dates.short(task.completedDay)}", colors.done)
            }
        }

        // ------------------------------------------------------------ Dates
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DateCard("Début", task.startDay, Modifier.weight(1f).fillMaxHeight()) { pickStart = true }
            DateCard("Fin", task.endDay, Modifier.weight(1f).fillMaxHeight()) { pickEnd = true }
        }
        val duration = StatusRules.durationDays(task.startDay, task.endDay)
        Text(
            if (duration == 1L) "Événement ponctuel · 1 jour" else "Durée : $duration jours calendaires",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, start = 4.dp),
        )

        // ------------------------------------------------------------ Avancement
        SectionTitle("Avancement")
        ProgressEditor(task.progress, baseColor, onCommit = { p ->
            if (p >= 100 && task.progress < 100) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            vm.setProgress(task.id, p)
        })
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CompleteButton(done = task.progress >= 100, modifier = Modifier.weight(1f)) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (task.progress < 100) vm.completeTask(task.id) else vm.setProgress(task.id, 0)
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { flushText(); vm.annotationTarget = AnnotationTarget(task.id, null) },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Outlined.AddComment, null)
            Spacer(Modifier.width(10.dp))
            Text("Ajouter un point d'avancement", style = MaterialTheme.typography.titleSmall)
        }

        // ------------------------------------------------------------ Attente / blocage
        SectionTitle("Attente ou blocage")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.PauseCircle, null, tint = if (task.blocked) colors.blocked else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("En attente / bloquée", style = MaterialTheme.typography.bodyLarge)
                Text("Le retard éventuel reste signalé.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = task.blocked, onCheckedChange = { vm.updateTask(latest.copy(blocked = it)) })
        }
        AnimatedVisibility(task.blocked) {
            OutlinedTextField(
                value = blockedReason, onValueChange = { blockedReason = it },
                label = { Text("Motif (ex. attente du vote du budget)") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(12.dp),
            )
        }

        // ------------------------------------------------------------ Notes
        SectionTitle("Notes")
        OutlinedTextField(
            value = notes, onValueChange = { notes = it },
            placeholder = { Text("Description ou notes générales") },
            modifier = Modifier.fillMaxWidth(), minLines = 2, shape = RoundedCornerShape(12.dp),
        )

        // ------------------------------------------------------------ Options facultatives
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { moreOptions = !moreOptions }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Priorité, couleur et rappel", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Icon(if (moreOptions) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = MaterialTheme.colorScheme.primary)
        }
        AnimatedVisibility(moreOptions) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Flag, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Priorité", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(6.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Priority.entries.forEachIndexed { i, p ->
                        SegmentedButton(
                            selected = task.priority == p.value,
                            onClick = { vm.updateTask(latest.copy(priority = p.value)) },
                            shape = SegmentedButtonDefaults.itemShape(i, Priority.entries.size),
                        ) { Text(p.label, maxLines = 1) }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Couleur", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    if (task.color != null) TextButton(onClick = { vm.updateTask(latest.copy(color = null)) }) { Text("Couleur du groupe") }
                }
                ColorPalettePicker(task.color, GroupPalette.colors, onSelect = { vm.updateTask(latest.copy(color = it)) })
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.NotificationsNone, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        task.reminderDay?.let { "Rappel le ${Dates.short(it)}" } ?: "Aucun rappel personnalisé",
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                    )
                    if (task.reminderDay != null) TextButton(onClick = { vm.updateTask(latest.copy(reminderDay = null)) }) { Text("Retirer") }
                    TextButton(onClick = { pickReminder = true }) { Text(if (task.reminderDay == null) "Définir" else "Modifier") }
                }
                val s by vm.settings.collectAsState()
                if (task.reminderDay != null && s?.remindersEnabled != true) {
                    Text(
                        "Activez les rappels dans les Paramètres pour recevoir cette notification.",
                        style = MaterialTheme.typography.bodySmall, color = colors.warning,
                    )
                }
            }
        }

        // ------------------------------------------------------------ Historique
        SectionTitle("Historique")
        HistoryTimeline(
            annotations = annotations, events = events,
            onEdit = { vm.annotationTarget = AnnotationTarget(task.id, it) },
        )
    }

    if (pickStart) DayPickerDialog(task.startDay, { pickStart = false }, { d ->
        vm.updateTask(latest.copy(startDay = d, endDay = maxOf(d, latest.endDay)))
    }, title = "Date de début")
    if (pickEnd) DayPickerDialog(task.endDay, { pickEnd = false }, { d ->
        vm.updateTask(latest.copy(endDay = d, startDay = minOf(d, latest.startDay)))
    }, title = "Date de fin")
    if (pickReminder) DayPickerDialog(task.reminderDay ?: StatusRules.today(), { pickReminder = false }, { d ->
        vm.updateTask(latest.copy(reminderDay = d))
    }, title = "Date du rappel")
    if (moveDialog) MoveToGroupDialog(vm, task.groupId, onDismiss = { moveDialog = false }) { gid -> vm.moveTaskToGroup(task.id, gid) }
}

@Composable
private fun DateCard(label: String, day: Long, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.EditCalendar, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Text(Dates.full(day), style = MaterialTheme.typography.titleSmall)
            Text(Dates.relative(day), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Curseur + saisie numérique précise + raccourcis 0/25/50/75/100 %. */
@Composable
fun ProgressEditor(progress: Int, color: Color, onCommit: (Int) -> Unit) {
    var value by remember(progress) { mutableFloatStateOf(progress.toFloat()) }
    var text by remember(progress) { mutableStateOf(progress.toString()) }
    val focus = LocalFocusManager.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${value.roundToInt()} %", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = color, modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = text,
                onValueChange = { s -> text = s.filter(Char::isDigit).take(3) },
                suffix = { Text("%") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    val p = text.toIntOrNull()?.coerceIn(0, 100) ?: progress
                    value = p.toFloat(); text = p.toString(); focus.clearFocus(); onCommit(p)
                }),
                modifier = Modifier.width(104.dp),
                shape = RoundedCornerShape(12.dp),
            )
        }
        Slider(
            value = value,
            onValueChange = { value = it; text = it.roundToInt().toString() },
            onValueChangeFinished = { onCommit(value.roundToInt()) },
            valueRange = 0f..100f,
            colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = color, activeTrackColor = color),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 25, 50, 75, 100).forEach { p ->
                FilterChip(
                    selected = progress == p,
                    onClick = { value = p.toFloat(); text = p.toString(); onCommit(p) },
                    label = { Text(if (p == 100) "100" else "$p", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CompleteButton(done: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalGanttColors.current
    val reduce = LocalReduceMotion.current
    val scale by animateFloatAsState(
        if (done) 1f else 0.6f,
        if (reduce) spring(stiffness = Spring.StiffnessHigh) else spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow),
        label = "check",
    )
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(48.dp).animateContentSize(),
        shape = RoundedCornerShape(14.dp),
        colors = if (done) ButtonDefaults.filledTonalButtonColors(containerColor = colors.done.copy(alpha = 0.16f), contentColor = colors.done)
        else ButtonDefaults.filledTonalButtonColors(),
    ) {
        Icon(if (done) Icons.Outlined.TaskAlt else Icons.Outlined.Check, null, Modifier.scale(if (done) scale else 1f))
        Spacer(Modifier.width(8.dp))
        Text(if (done) "Terminée · rouvrir" else "Terminer la tâche")
    }
}

// ============================================================================ Historique

private sealed interface HistoryItem {
    val day: Long
    val ts: Long

    data class Note(val a: AnnotationEntity) : HistoryItem {
        override val day get() = a.day
        override val ts get() = a.createdAt
    }

    data class Event(val e: TaskEventEntity) : HistoryItem {
        override val day get() = e.day
        override val ts get() = e.timestamp
    }
}

@Composable
fun HistoryTimeline(annotations: List<AnnotationEntity>, events: List<TaskEventEntity>, onEdit: (AnnotationEntity) -> Unit) {
    val items = remember(annotations, events) {
        (annotations.map { HistoryItem.Note(it) } + events.map { HistoryItem.Event(it) })
            .sortedWith(compareByDescending<HistoryItem> { it.day }.thenByDescending { it.ts })
    }
    if (items.isEmpty()) {
        Text(
            "Aucun point d'avancement pour l'instant.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val line = MaterialTheme.colorScheme.outlineVariant
    Column {
        items.forEachIndexed { i, item ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                // Rail de la timeline
                Box(Modifier.width(36.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Box(
                        Modifier
                            .padding(top = if (i == 0) 14.dp else 0.dp)
                            .width(2.dp)
                            .fillMaxHeight(if (i == items.lastIndex) 0.25f else 1f)
                            .background(line),
                    )
                    when (item) {
                        is HistoryItem.Note -> AnnotationTypeIcon(AnnotationType.fromCode(item.a.type), Modifier.padding(top = 2.dp), size = 28.dp)
                        is HistoryItem.Event -> Box(
                            Modifier.padding(top = 10.dp).size(10.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .padding(bottom = 16.dp)
                        .then(if (item is HistoryItem.Note) Modifier.clip(RoundedCornerShape(10.dp)).clickable { onEdit(item.a) } else Modifier),
                ) {
                    Text(Dates.full(item.day), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    when (item) {
                        is HistoryItem.Note -> {
                            val t = AnnotationType.fromCode(item.a.type)
                            Text(item.a.title, style = MaterialTheme.typography.titleSmall)
                            if (item.a.comment.isNotBlank()) {
                                Text(item.a.comment, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))
                            }
                            val meta = listOfNotNull(t?.label, item.a.progress?.let { "Avancement enregistré : $it %" })
                            if (meta.isNotEmpty()) {
                                Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        is HistoryItem.Event -> Text(eventText(item.e), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

fun eventText(e: TaskEventEntity): String = when (e.kind) {
    EventKind.PROGRESS -> "Avancement : ${e.oldValue} % → ${e.newValue} %"
    EventKind.DATES -> {
        fun r(v: String) = v.split(":").mapNotNull { it.toLongOrNull() }.let { if (it.size == 2) Dates.range(it[0], it[1]) else v }
        "Dates prévues : ${r(e.oldValue)}  ⟶  ${r(e.newValue)}"
    }
    EventKind.CREATED -> if (e.newValue == "import") "Tâche importée" else "Tâche créée"
    else -> e.kind
}

@Composable
fun MoveToGroupDialog(vm: MainViewModel, currentGroupId: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val planning by vm.planning.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Déplacer vers") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                planning.groups.filter { !it.archived && it.id != currentGroupId }.forEach { g ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPick(g.id); onDismiss() }.padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(g.color)))
                        Spacer(Modifier.width(12.dp))
                        Text(g.name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
