package com.gantt.personal.ui.planning

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.gantt.personal.R
import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.data.db.GroupEntity
import com.gantt.personal.domain.AnnotationType
import com.gantt.personal.domain.Dates
import com.gantt.personal.domain.StatusRules
import com.gantt.personal.domain.TimeStatus
import com.gantt.personal.gantt.GanttCallbacks
import com.gantt.personal.gantt.GanttChart
import com.gantt.personal.gantt.GanttDims
import com.gantt.personal.gantt.GanttLayout
import com.gantt.personal.gantt.Scale
import com.gantt.personal.ui.AnnotationTarget
import com.gantt.personal.ui.MainViewModel
import com.gantt.personal.ui.Tab
import com.gantt.personal.ui.components.AnnotationTypeIcon
import com.gantt.personal.ui.components.DayPickerDialog
import com.gantt.personal.ui.sheet.DeleteGroupDialog
import com.gantt.personal.ui.sheet.GroupEditorDialog
import com.gantt.personal.ui.sheet.MoveToGroupDialog
import com.gantt.personal.ui.sheet.NewTaskSheet
import com.gantt.personal.ui.theme.LocalGanttColors
import com.gantt.personal.ui.theme.LocalReduceMotion
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

private data class MenuAt(val id: Long, val at: Offset)
private data class AnnotationPopup(val taskId: Long, val items: List<AnnotationEntity>, val at: Offset)

@OptIn(kotlinx.coroutines.FlowPreview::class)
@Composable
fun PlanningScreen(vm: MainViewModel, onImportExcel: () -> Unit) {
    val planning by vm.planning.collectAsState()
    val settings by vm.settings.collectAsState()
    val colors = LocalGanttColors.current
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val screenW = LocalConfiguration.current.screenWidthDp
    val labelWidth = when {
        vm.fullscreen && landscape -> 230.dp
        landscape -> 210.dp
        screenW >= 600 -> 220.dp
        else -> 138.dp
    }
    val today = StatusRules.today()

    // ------------------------------------------------------------------ Animations
    // Repli / déploiement des groupes
    val expansion = remember { mutableStateMapOf<Long, Float>() }
    val anims = remember { HashMap<Long, Animatable<Float, androidx.compose.animation.core.AnimationVector1D>>() }
    LaunchedEffect(planning.groups) {
        for (g in planning.groups) {
            val target = if (g.collapsed) 0f else 1f
            val a = anims.getOrPut(g.id) { Animatable(target).also { expansion[g.id] = target } }
            if (a.targetValue != target) {
                launch {
                    a.animateTo(target, tween(if (reduceMotion) 0 else 260)) { expansion[g.id] = value }
                }
            }
        }
    }
    // Progression animée des barres
    val progressAnim = remember { mutableStateMapOf<Long, Float>() }
    val pAnims = remember { HashMap<Long, Animatable<Float, androidx.compose.animation.core.AnimationVector1D>>() }
    LaunchedEffect(planning.tasks) {
        for (t in planning.tasks) {
            val target = t.progress.toFloat()
            val a = pAnims[t.id]
            if (a == null) {
                pAnims[t.id] = Animatable(target); progressAnim[t.id] = target
            } else if (a.targetValue != target) {
                launch { a.animateTo(target, tween(if (reduceMotion) 0 else 550)) { progressAnim[t.id] = value } }
            }
        }
    }
    // Apparition du diagramme
    val appear = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(planning.loaded) { if (planning.loaded) appear.animateTo(1f, tween(if (reduceMotion) 0 else 520)) }

    // ------------------------------------------------------------------ Mise en page des lignes
    val groupH = with(density) { GanttDims.GroupRow.toPx() }
    val taskH = with(density) { GanttDims.TaskRow.toPx() }
    val groups = vm.ganttGroups(planning, settings)
    val visibleTasks = vm.ganttTasksByGroup(planning, settings)
    val layout = GanttLayout.build(
        groups, visibleTasks, planning.tasksByGroup.mapValues { (_, l) -> l.filter { !it.archived } },
        planning.annotationsByTask, { g -> expansion[g.id] ?: if (g.collapsed) 0f else 1f }, groupH, taskH,
    )

    // Position initiale : aujourd'hui (une seule fois ; ensuite la position est toujours conservée).
    LaunchedEffect(planning.loaded) {
        if (planning.loaded && !vm.viewportInitialized) {
            vm.viewportInitialized = true
            kotlinx.coroutines.delay(30)
            vm.viewport.goTo(today, instant = true)
        }
    }
    LaunchedEffect(vm.fitAllRequested) {
        if (vm.fitAllRequested) {
            vm.fitAllRequested = false
            kotlinx.coroutines.delay(60)
            fitAll(vm, reduceMotion)
        }
    }
    // Mémorisation du niveau de zoom
    LaunchedEffect(Unit) {
        snapshotFlow { vm.viewport.ppdDp }.debounce(800).collect { vm.persistZoom() }
    }

    var taskMenu by remember { mutableStateOf<MenuAt?>(null) }
    var groupMenu by remember { mutableStateOf<MenuAt?>(null) }
    var annPopup by remember { mutableStateOf<AnnotationPopup?>(null) }
    var newTask by remember { mutableStateOf<Long?>(null) } // id de groupe pré-sélectionné (0 = aucun)
    var newGroup by remember { mutableStateOf(false) }
    var editGroup by remember { mutableStateOf<GroupEntity?>(null) }
    var deleteGroup by remember { mutableStateOf<GroupEntity?>(null) }
    var moveTask by remember { mutableStateOf<Long?>(null) }
    var goToDate by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(colors.canvas)) {
        Column(Modifier.fillMaxSize()) {
            AnimatedVisibility(!vm.fullscreen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
                    PlanningTopBar(
                        vm = vm,
                        hideCompleted = settings?.hideCompleted == true,
                        onToday = { scope.launch { vm.viewport.goTo(today, reduceMotion) } },
                        onScale = { s -> scope.launch { vm.viewport.setScale(s, reduceMotion) } },
                        onFitAll = { scope.launch { fitAll(vm, reduceMotion) } },
                        onGoToDate = { goToDate = true },
                        onNewGroup = { newGroup = true },
                    )
                    if (planning.tasks.isNotEmpty() && !landscape) {
                        SummaryStrip(vm, settings?.summaryExpanded != false) { vm.setSummaryExpanded(it) }
                    }
                    AnimatedVisibility(vm.editMode) {
                        Row(
                            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.EditCalendar, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "Mode édition : faites glisser une barre ou ses extrémités.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { vm.editMode = false }) { Text("Terminer") }
                        }
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (planning.loaded && planning.groups.none { !it.archived }) {
                    EmptyPlanning(onCreateGroup = { newGroup = true }, onImport = onImportExcel)
                } else {
                    GanttChart(
                        layout = layout,
                        viewport = vm.viewport,
                        labelWidth = labelWidth,
                        editMode = vm.editMode,
                        selectedTaskId = vm.openTaskId ?: taskMenu?.id,
                        progressOf = { id, actual -> progressAnim[id] ?: actual.toFloat() },
                        appear = appear.value,
                        callbacks = GanttCallbacks(
                            onTaskTap = { vm.openTaskId = it },
                            onTaskLongPress = { id, at -> taskMenu = MenuAt(id, at) },
                            onGroupTap = { vm.toggleGroup(it) },
                            onGroupLongPress = { id, at -> groupMenu = MenuAt(id, at) },
                            onAnnotationsTap = { taskId, items, at -> annPopup = AnnotationPopup(taskId, items, at) },
                            onTaskDatesChanged = { id, s, e -> vm.setTaskDates(id, s, e) },
                        ),
                        modifier = Modifier.fillMaxSize().testTag("gantt"),
                        today = today,
                    )
                }

                // Menus contextuels ancrés à l'endroit touché
                taskMenu?.let { m ->
                    Box(Modifier.offset { IntOffset(m.at.x.toInt(), m.at.y.toInt()) }) {
                        DropdownMenu(expanded = true, onDismissRequest = { taskMenu = null }, offset = DpOffset(0.dp, 0.dp)) {
                            val t = planning.taskById[m.id]
                            if (t != null) {
                                Text(
                                    t.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 260.dp),
                                )
                                HorizontalDivider()
                            }
                            DropdownMenuItem(text = { Text("Modifier") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { vm.openTaskId = m.id; taskMenu = null })
                            DropdownMenuItem(text = { Text("Ajouter un point d'avancement") }, leadingIcon = { Icon(Icons.Outlined.AddComment, null) }, onClick = { vm.annotationTarget = AnnotationTarget(m.id, null); taskMenu = null })
                            DropdownMenuItem(text = { Text("Dupliquer") }, leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) }, onClick = { vm.duplicateTask(m.id); taskMenu = null })
                            DropdownMenuItem(text = { Text("Déplacer vers un autre groupe") }, leadingIcon = { Icon(Icons.Outlined.DriveFileMove, null) }, onClick = { moveTask = m.id; taskMenu = null })
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Supprimer", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { vm.deleteTask(m.id); taskMenu = null },
                            )
                        }
                    }
                }
                groupMenu?.let { m ->
                    val g = planning.groupById[m.id]
                    Box(Modifier.offset { IntOffset(m.at.x.toInt(), m.at.y.toInt()) }) {
                        DropdownMenu(expanded = true, onDismissRequest = { groupMenu = null }) {
                            if (g != null) {
                                DropdownMenuItem(text = { Text("Ajouter une tâche") }, leadingIcon = { Icon(Icons.Outlined.Add, null) }, onClick = { newTask = g.id; groupMenu = null })
                                DropdownMenuItem(text = { Text("Renommer / couleur") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { editGroup = g; groupMenu = null })
                                DropdownMenuItem(text = { Text("Monter") }, leadingIcon = { Icon(Icons.Outlined.ArrowUpward, null) }, onClick = { vm.moveGroup(g.id, -1); groupMenu = null })
                                DropdownMenuItem(text = { Text("Descendre") }, leadingIcon = { Icon(Icons.Outlined.ArrowDownward, null) }, onClick = { vm.moveGroup(g.id, 1); groupMenu = null })
                                DropdownMenuItem(text = { Text("Archiver") }, leadingIcon = { Icon(Icons.Outlined.Archive, null) }, onClick = { vm.archiveGroup(g.id, true); groupMenu = null })
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Supprimer", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { deleteGroup = g; groupMenu = null },
                                )
                            }
                        }
                    }
                }
                annPopup?.let { p ->
                    AnnotationPopupCard(p, vm, onDismiss = { annPopup = null })
                }

                // Commandes flottantes
                if (vm.fullscreen) {
                    Column(
                        Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 58.dp, end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SmallFloatingActionButton(onClick = { vm.fullscreen = false }, containerColor = MaterialTheme.colorScheme.surface) {
                            Icon(Icons.Outlined.FullscreenExit, "Quitter le plein écran")
                        }
                        SmallFloatingActionButton(onClick = { scope.launch { vm.viewport.goTo(today, reduceMotion) } }, containerColor = MaterialTheme.colorScheme.surface) {
                            Icon(Icons.Outlined.Today, "Aujourd'hui")
                        }
                        SmallFloatingActionButton(onClick = { scope.launch { fitAll(vm, reduceMotion) } }, containerColor = MaterialTheme.colorScheme.surface) {
                            Icon(Icons.Outlined.ZoomOutMap, "Tout afficher")
                        }
                    }
                } else if (planning.groups.any { !it.archived }) {
                    FloatingActionButton(
                        onClick = { newTask = 0L },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp).testTag("fab_new_task"),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(18.dp),
                    ) { Icon(Icons.Outlined.Add, "Nouvelle tâche") }
                }
            }
        }
    }

    newTask?.let { gid ->
        NewTaskSheet(vm, gid.takeIf { it != 0L }, null, onDismiss = { newTask = null }) { createdId ->
            scope.launch {
                planning.taskById[createdId]?.let { vm.viewport.goTo(it.startDay, reduceMotion) }
            }
        }
    }
    if (newGroup) GroupEditorDialog(vm, null) { newGroup = false }
    editGroup?.let { g -> GroupEditorDialog(vm, g) { editGroup = null } }
    deleteGroup?.let { g -> DeleteGroupDialog(vm, g) { deleteGroup = null } }
    moveTask?.let { id ->
        val gid = planning.taskById[id]?.groupId ?: 0L
        MoveToGroupDialog(vm, gid, onDismiss = { moveTask = null }) { vm.moveTaskToGroup(id, it) }
    }
    if (goToDate) DayPickerDialog(today, { goToDate = false }, { d -> scope.launch { vm.viewport.goTo(d, reduceMotion) } }, "Aller à la date")
}

private suspend fun fitAll(vm: MainViewModel, reduceMotion: Boolean) {
    val p = vm.planning.value
    val ts = p.tasks.filter { !it.archived }
    if (ts.isEmpty()) {
        vm.viewport.goTo(StatusRules.today(), reduceMotion)
    } else {
        vm.viewport.fit(ts.minOf { it.startDay }, ts.maxOf { it.endDay }, reduceMotion)
    }
}

@Composable
private fun PlanningTopBar(
    vm: MainViewModel,
    hideCompleted: Boolean,
    onToday: () -> Unit,
    onScale: (Scale) -> Unit,
    onFitAll: () -> Unit,
    onGoToDate: () -> Unit,
    onNewGroup: () -> Unit,
) {
    var scaleMenu by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground), null,
            tint = Color.Unspecified, modifier = Modifier.size(34.dp).offset(x = (-6).dp),
        )
        Text("Planning", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        Surface(
            onClick = onToday,
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.testTag("btn_today"),
        ) {
            Text(
                "Aujourd'hui", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        Box {
            IconButton(onClick = { scaleMenu = true }, modifier = Modifier.testTag("btn_scale")) {
                Icon(Icons.Outlined.CalendarMonth, "Échelle de temps")
            }
            DropdownMenu(scaleMenu, { scaleMenu = false }) {
                val current = vm.viewport.scale
                Scale.entries.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(s.label, fontWeight = if (s == current) FontWeight.SemiBold else FontWeight.Normal) },
                        trailingIcon = { if (s == current) Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)) },
                        onClick = { scaleMenu = false; onScale(s) },
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Afficher tout le planning") }, leadingIcon = { Icon(Icons.Outlined.ZoomOutMap, null) }, onClick = { scaleMenu = false; onFitAll() })
                DropdownMenuItem(text = { Text("Aller à une date…") }, leadingIcon = { Icon(Icons.Outlined.Today, null) }, onClick = { scaleMenu = false; onGoToDate() })
            }
        }
        IconButton(onClick = { vm.fullscreen = true }) { Icon(Icons.Outlined.Fullscreen, "Plein écran") }
        Box {
            IconButton(onClick = { more = true }) { Icon(Icons.Outlined.MoreVert, "Plus d'options") }
            DropdownMenu(more, { more = false }) {
                DropdownMenuItem(
                    text = { Text(if (vm.editMode) "Quitter le mode édition" else "Mode édition (glisser les barres)") },
                    leadingIcon = { Icon(Icons.Outlined.EditCalendar, null) },
                    onClick = { more = false; vm.editMode = !vm.editMode },
                )
                DropdownMenuItem(text = { Text("Replier tous les groupes") }, leadingIcon = { Icon(Icons.Outlined.UnfoldLess, null) }, onClick = { more = false; vm.setAllCollapsed(true) })
                DropdownMenuItem(text = { Text("Déplier tous les groupes") }, leadingIcon = { Icon(Icons.Outlined.UnfoldMore, null) }, onClick = { more = false; vm.setAllCollapsed(false) })
                DropdownMenuItem(
                    text = { Text(if (hideCompleted) "Afficher les tâches terminées" else "Masquer les tâches terminées") },
                    leadingIcon = { Icon(if (hideCompleted) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, null) },
                    onClick = { more = false; vm.setHideCompleted(!hideCompleted) },
                )
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Nouveau groupe") }, leadingIcon = { Icon(Icons.Outlined.Add, null) }, onClick = { more = false; onNewGroup() })
            }
        }
    }
}

/** Résumé compact et repliable : en cours, terminées, en retard, prochaine échéance. */
@Composable
private fun SummaryStrip(vm: MainViewModel, expanded: Boolean, onToggle: (Boolean) -> Unit) {
    val planning by vm.planning.collectAsState()
    val c = LocalGanttColors.current
    val today = StatusRules.today()
    val active = planning.tasks.filter { t -> !t.archived && planning.groupById[t.groupId]?.archived == false }
    val statuses = active.map { StatusRules.timeStatus(it.startDay, it.endDay, it.progress, today) }
    val inProgress = statuses.count { it == TimeStatus.IN_PROGRESS }
    val done = statuses.count { it == TimeStatus.DONE }
    val late = statuses.count { it == TimeStatus.LATE }
    val next = active.filter { it.progress < 100 && it.endDay >= today }.minByOrNull { it.endDay }

    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable { onToggle(!expanded) }
                .padding(horizontal = 12.dp, vertical = if (expanded) 10.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (expanded) {
                Stat("$inProgress", "en cours", c.inProgress, Modifier.weight(1f))
                Stat("$done", "terminées", c.done, Modifier.weight(1f))
                Stat("$late", "en retard", if (late > 0) c.late else c.textSecondary, Modifier.weight(1f))
                Column(Modifier.weight(1.6f)) {
                    Text("Prochaine échéance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        next?.let { "${Dates.compact(it.endDay)} · ${it.title}" } ?: "—",
                        style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    "$inProgress en cours · $done terminées · $late en retard",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                )
            }
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, "Replier le résumé", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Stat(value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AnnotationPopupCard(p: AnnotationPopup, vm: MainViewModel, onDismiss: () -> Unit) {
    val density = LocalDensity.current
    val planning by vm.planning.collectAsState()
    val task = planning.taskById[p.taskId]
    val x = with(density) { (p.at.x - 150.dp.toPx()).coerceAtLeast(8.dp.toPx()) }.toInt()
    val y = with(density) { (p.at.y + 14.dp.toPx()) }.toInt()
    Popup(
        offset = IntOffset(x, y),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            shadowElevation = 10.dp,
            modifier = Modifier.widthIn(min = 240.dp, max = 320.dp).heightIn(max = 380.dp),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp)) {
                if (task != null) {
                    Text(task.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                }
                p.items.sortedBy { it.day }.forEachIndexed { i, a ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    val type = AnnotationType.fromCode(a.type)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                            onDismiss(); vm.annotationTarget = AnnotationTarget(a.taskId, a)
                        },
                    ) {
                        AnnotationTypeIcon(type, size = 30.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(Dates.full(a.day) + (type?.let { " · ${it.label}" } ?: ""), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(a.title, style = MaterialTheme.typography.titleSmall)
                            if (a.comment.isNotBlank()) Text(a.comment, style = MaterialTheme.typography.bodySmall)
                            a.progress?.let { Text("Avancement enregistré : $it %", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { onDismiss(); vm.annotationTarget = AnnotationTarget(p.taskId, null) }) {
                    Icon(Icons.Outlined.AddComment, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Ajouter un point")
                }
            }
        }
    }
}

@Composable
private fun EmptyPlanning(onCreateGroup: () -> Unit, onImport: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground), null,
            tint = Color.Unspecified, modifier = Modifier.size(120.dp),
        )
        Text("Votre planning est vide", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Créez un premier groupe (un projet ou une thématique), ou importez votre fichier Excel existant.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onCreateGroup, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("btn_create_group")) {
            Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(8.dp)); Text("Créer un groupe")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onImport, shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Outlined.FileUpload, null); Spacer(Modifier.width(8.dp)); Text("Importer un fichier Excel")
        }
    }
}
