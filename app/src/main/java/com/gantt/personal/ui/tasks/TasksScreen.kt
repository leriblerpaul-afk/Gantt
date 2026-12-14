package com.gantt.personal.ui.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.data.db.GroupEntity
import com.gantt.personal.data.db.TaskEntity
import com.gantt.personal.data.prefs.TaskFilter
import com.gantt.personal.domain.Dates
import com.gantt.personal.domain.StatusRules
import com.gantt.personal.ui.MainViewModel
import com.gantt.personal.ui.Overlay
import com.gantt.personal.ui.components.MiniProgress
import com.gantt.personal.ui.components.StatusPill
import com.gantt.personal.ui.components.statusLook
import com.gantt.personal.ui.sheet.DeleteGroupDialog
import com.gantt.personal.ui.sheet.GroupEditorDialog
import com.gantt.personal.ui.sheet.NewTaskSheet
import com.gantt.personal.ui.theme.LocalGanttColors

private sealed interface ListItem {
    val key: String

    data class Header(val group: GroupEntity, val total: Int, val done: Int, val avg: Int) : ListItem {
        override val key get() = "g${group.id}"
    }

    data class TaskItem(val task: TaskEntity, val color: Long, val annCount: Int, val match: AnnotationEntity?) : ListItem {
        override val key get() = "t${task.id}"
    }
}

/** Vue liste : consultation et modification rapides, recherche et filtres mémorisés. */
@Composable
fun TasksScreen(vm: MainViewModel) {
    val planning by vm.planning.collectAsState()
    val settings by vm.settings.collectAsState()
    val c = LocalGanttColors.current
    val today = StatusRules.today()
    val filter = settings?.filter ?: TaskFilter.ALL
    val groupFilter = settings?.groupFilter ?: 0L
    val hideCompleted = settings?.hideCompleted == true
    var reorder by remember { mutableStateOf(false) }
    var groupMenu by remember { mutableStateOf(false) }
    var newGroup by remember { mutableStateOf(false) }
    var editGroup by remember { mutableStateOf<GroupEntity?>(null) }
    var deleteGroup by remember { mutableStateOf<GroupEntity?>(null) }
    var newTaskIn by remember { mutableStateOf<Long?>(null) }

    val q = vm.fold(vm.query.trim())
    val listItems = remember(planning, filter, groupFilter, hideCompleted, q) {
        val out = ArrayList<ListItem>()
        for (g in planning.groups.filter { !it.archived && (groupFilter == 0L || it.id == groupFilter) }) {
            val all = planning.tasksByGroup[g.id].orEmpty().filter { !it.archived }
            val groupMatches = q.isNotEmpty() && vm.fold(g.name).contains(q)
            val rows = all.mapNotNull { t ->
                if (hideCompleted && t.progress >= 100 && filter != TaskFilter.DONE) return@mapNotNull null
                if (!vm.matchesFilter(t, filter, today)) return@mapNotNull null
                val anns = planning.annotationsByTask[t.id].orEmpty()
                var match: AnnotationEntity? = null
                if (q.isNotEmpty() && !groupMatches) {
                    val inTask = vm.fold(t.title).contains(q) || vm.fold(t.notes).contains(q)
                    match = anns.lastOrNull { vm.fold(it.title).contains(q) || vm.fold(it.comment).contains(q) }
                    if (!inTask && match == null) return@mapNotNull null
                }
                ListItem.TaskItem(t, t.color ?: g.color, anns.size, match)
            }
            if (rows.isEmpty() && (q.isNotEmpty() || filter != TaskFilter.ALL)) continue
            out += ListItem.Header(g, all.size, all.count { it.progress >= 100 }, if (all.isEmpty()) 0 else all.sumOf { it.progress } / all.size)
            if (!g.collapsed || q.isNotEmpty() || filter != TaskFilter.ALL) out += rows
        }
        out
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Tâches", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { vm.overlay = Overlay.Activity }) { Icon(Icons.Outlined.History, "Activité récente") }
            IconButton(onClick = { reorder = !reorder }) {
                Icon(if (reorder) Icons.Outlined.Check else Icons.Outlined.SwapVert, if (reorder) "Terminer la réorganisation" else "Réorganiser")
            }
            IconButton(onClick = { newGroup = true }, modifier = Modifier.testTag("btn_new_group")) { Icon(Icons.Outlined.Add, "Nouveau groupe") }
        }
        // Recherche
        TextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            placeholder = { Text("Rechercher une tâche, un groupe, une annotation") },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            trailingIcon = { if (vm.query.isNotEmpty()) IconButton(onClick = { vm.query = "" }) { Icon(Icons.Outlined.Close, "Effacer") } },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("search"),
        )
        // Filtres
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TaskFilter.entries.forEach { f ->
                FilterChip(selected = filter == f, onClick = { vm.setFilter(f) }, label = { Text(f.label) })
            }
            Box {
                FilterChip(
                    selected = groupFilter != 0L,
                    onClick = { groupMenu = true },
                    label = { Text(planning.groupById[groupFilter]?.name ?: "Par groupe", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = { Icon(Icons.Outlined.ExpandMore, null, Modifier.size(16.dp)) },
                )
                DropdownMenu(groupMenu, { groupMenu = false }) {
                    DropdownMenuItem(text = { Text("Tous les groupes") }, onClick = { vm.setGroupFilter(0L); groupMenu = false })
                    planning.groups.filter { !it.archived }.forEach { g ->
                        DropdownMenuItem(
                            text = { Text(g.name) },
                            leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(Color(g.color))) },
                            onClick = { vm.setGroupFilter(g.id); groupMenu = false },
                        )
                    }
                }
            }
            FilterChip(selected = hideCompleted, onClick = { vm.setHideCompleted(!hideCompleted) }, label = { Text("Masquer terminées") })
        }

        if (listItems.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (planning.tasks.isEmpty()) "Aucune tâche. Créez un groupe puis ajoutez vos tâches." else "Aucun résultat.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().testTag("task_list"), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
                items(listItems, key = { it.key }) { item ->
                    when (item) {
                        is ListItem.Header -> GroupHeader(
                            item, reorder,
                            onToggle = { vm.toggleGroup(item.group.id) },
                            onUp = { vm.moveGroup(item.group.id, -1) }, onDown = { vm.moveGroup(item.group.id, 1) },
                            onAddTask = { newTaskIn = item.group.id },
                            onEdit = { editGroup = item.group },
                            onArchive = { vm.archiveGroup(item.group.id, true) },
                            onDelete = { deleteGroup = item.group },
                            modifier = Modifier.animateItem(),
                        )
                        is ListItem.TaskItem -> TaskRow(
                            item, reorder, today, c,
                            onClick = { vm.openTaskId = item.task.id },
                            onComplete = { vm.completeTask(item.task.id) },
                            onUp = { vm.moveTask(item.task.id, -1) }, onDown = { vm.moveTask(item.task.id, 1) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
    if (newGroup) GroupEditorDialog(vm, null) { newGroup = false }
    editGroup?.let { GroupEditorDialog(vm, it) { editGroup = null } }
    deleteGroup?.let { DeleteGroupDialog(vm, it) { deleteGroup = null } }
    newTaskIn?.let { gid -> NewTaskSheet(vm, gid, null, onDismiss = { newTaskIn = null }) { } }
}

@Composable
private fun GroupHeader(
    h: ListItem.Header,
    reorder: Boolean,
    onToggle: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onAddTask: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onToggle).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(h.group.color)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(h.group.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${h.done}/${h.total} terminées · ${h.avg} %", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                MiniProgress(h.avg, Color(h.group.color), Modifier.width(56.dp), 4.dp)
            }
        }
        if (reorder) {
            IconButton(onClick = onUp) { Icon(Icons.Outlined.ArrowUpward, "Monter le groupe") }
            IconButton(onClick = onDown) { Icon(Icons.Outlined.ArrowDownward, "Descendre le groupe") }
        } else {
            Icon(
                Icons.Outlined.ExpandMore, if (h.group.collapsed) "Déplier" else "Replier",
                Modifier.size(20.dp).graphicsRotation(if (h.group.collapsed) -90f else 0f), tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Actions du groupe") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Ajouter une tâche") }, leadingIcon = { Icon(Icons.Outlined.Add, null) }, onClick = { menu = false; onAddTask() })
                    DropdownMenuItem(text = { Text("Renommer / couleur") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("Archiver") }, leadingIcon = { Icon(Icons.Outlined.Archive, null) }, onClick = { menu = false; onArchive() })
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Supprimer", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
    }
}

private fun Modifier.graphicsRotation(deg: Float) = this.rotate(deg)

@Composable
private fun TaskRow(
    r: ListItem.TaskItem,
    reorder: Boolean,
    today: Long,
    c: com.gantt.personal.ui.theme.GanttColors,
    onClick: () -> Unit,
    onComplete: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    modifier: Modifier,
) {
    val t = r.task
    val look = statusLook(t, c, today)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (c.isDark) 0.dp else 0.5.dp,
        tonalElevation = if (c.isDark) 2.dp else 0.dp,
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(Dates.range(t.startDay, t.endDay), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiniProgress(t.progress, Color(r.color), Modifier.width(72.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("${t.progress} %", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(10.dp))
                    StatusPill(look.label, look.color)
                    if (t.blocked) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Outlined.PauseCircle, "En attente", tint = c.blocked, modifier = Modifier.size(16.dp))
                    }
                    if (r.annCount > 0) {
                        Spacer(Modifier.width(10.dp))
                        Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(3.dp))
                        Text("${r.annCount}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                r.match?.let { a ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${Dates.compact(a.day)} · ${a.title}${if (a.comment.isNotBlank()) " — ${a.comment}" else ""}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (reorder) {
                Column {
                    IconButton(onClick = onUp, modifier = Modifier.size(36.dp)) { Icon(Icons.Outlined.ArrowUpward, "Monter") }
                    IconButton(onClick = onDown, modifier = Modifier.size(36.dp)) { Icon(Icons.Outlined.ArrowDownward, "Descendre") }
                }
            } else if (t.progress < 100) {
                IconButton(onClick = onComplete) { Icon(Icons.Outlined.TaskAlt, "Terminer", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
