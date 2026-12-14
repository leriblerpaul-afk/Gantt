package com.gantt.personal.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gantt.personal.data.db.GroupEntity
import com.gantt.personal.domain.Dates
import com.gantt.personal.domain.GroupPalette
import com.gantt.personal.domain.StatusRules
import com.gantt.personal.ui.MainViewModel
import com.gantt.personal.ui.components.ColorPalettePicker
import com.gantt.personal.ui.components.DayPickerDialog

/** Création (group == null) ou modification d'un groupe : nom et couleur. */
@Composable
fun GroupEditorDialog(vm: MainViewModel, group: GroupEntity?, onDismiss: () -> Unit) {
    val planning by vm.planning.collectAsState()
    var name by remember { mutableStateOf(group?.name.orEmpty()) }
    var color by remember { mutableStateOf(group?.color ?: GroupPalette.forIndex(planning.groups.size)) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (group == null) "Nouveau groupe" else "Modifier le groupe") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Nom du projet ou de la thématique") },
                    singleLine = true, shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                Spacer(Modifier.height(16.dp))
                ColorPalettePicker(color, GroupPalette.colors, onSelect = { color = it })
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                if (group == null) vm.createGroup(name, color) else vm.updateGroup(group.copy(name = name.trim(), color = color))
                onDismiss()
            }) { Text(if (group == null) "Créer" else "Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
    if (group == null) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/** Suppression d'un groupe : supprimer aussi les tâches, ou les déplacer. */
@Composable
fun DeleteGroupDialog(vm: MainViewModel, group: GroupEntity, onDismiss: () -> Unit) {
    val planning by vm.planning.collectAsState()
    val count = planning.tasks.count { it.groupId == group.id }
    val others = planning.groups.filter { it.id != group.id && !it.archived }
    var moveMode by remember { mutableStateOf(false) }
    var target by remember { mutableLongStateOf(others.firstOrNull()?.id ?: 0L) }
    var menu by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Supprimer « ${group.name} » ?") },
        text = {
            Column {
                if (count == 0) {
                    Text("Ce groupe ne contient aucune tâche.")
                } else {
                    Text("Ce groupe contient $count tâche(s). Que souhaitez-vous en faire ?")
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().clickable { moveMode = false }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = !moveMode, onClick = { moveMode = false })
                        Text("Supprimer aussi les tâches et leurs annotations")
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = others.isNotEmpty()) { moveMode = true },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = moveMode, onClick = { moveMode = true }, enabled = others.isNotEmpty())
                        Text(if (others.isEmpty()) "Déplacer (aucun autre groupe)" else "Déplacer les tâches vers :")
                    }
                    if (moveMode) {
                        Box(Modifier.padding(start = 48.dp)) {
                            TextButton(onClick = { menu = true }) {
                                Text(others.firstOrNull { it.id == target }?.name ?: "Choisir", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(Icons.Outlined.ExpandMore, null)
                            }
                            DropdownMenu(menu, { menu = false }) {
                                others.forEach { g ->
                                    DropdownMenuItem(text = { Text(g.name) }, onClick = { target = g.id; menu = false })
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Une sauvegarde de sécurité est créée automatiquement, et la suppression peut être annulée.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.deleteGroup(group.id, if (moveMode && target != 0L) target else null)
                onDismiss()
            }) { Text("Supprimer", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Création rapide d'une tâche : seul l'intitulé est nécessaire. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewTaskSheet(vm: MainViewModel, initialGroupId: Long?, initialStart: Long?, onDismiss: () -> Unit, onCreated: (Long) -> Unit) {
    val planning by vm.planning.collectAsState()
    val groups = planning.groups.filter { !it.archived }
    val today = StatusRules.today()
    var title by remember { mutableStateOf("") }
    var groupId by remember { mutableLongStateOf(initialGroupId ?: groups.firstOrNull()?.id ?: 0L) }
    var start by remember { mutableLongStateOf(initialStart ?: today) }
    var end by remember { mutableLongStateOf((initialStart ?: today) + 13) }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    var groupMenu by remember { mutableStateOf(false) }
    var newGroup by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
        ) {
            Text("Nouvelle tâche", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = title, onValueChange = { title = it }, label = { Text("Intitulé") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().focusRequester(focus), shape = RoundedCornerShape(12.dp),
            )
            Spacer(Modifier.height(10.dp))
            Box {
                Surface(onClick = { groupMenu = true }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        val g = groups.firstOrNull { it.id == groupId }
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(g?.color ?: 0xFF94A3B8)))
                        Spacer(Modifier.width(10.dp))
                        Text(g?.name ?: "Choisir un groupe", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Outlined.ExpandMore, null)
                    }
                }
                DropdownMenu(groupMenu, { groupMenu = false }) {
                    groups.forEach { g ->
                        DropdownMenuItem(
                            text = { Text(g.name) },
                            leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(Color(g.color))) },
                            onClick = { groupId = g.id; groupMenu = false },
                        )
                    }
                    DropdownMenuItem(text = { Text("+ Nouveau groupe…") }, onClick = { groupMenu = false; newGroup = true })
                }
            }
            Spacer(Modifier.height(10.dp))
            Row {
                Surface(onClick = { pickStart = true }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Début", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Dates.short(start), style = MaterialTheme.typography.titleSmall)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Surface(onClick = { pickEnd = true }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Fin", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Dates.short(end), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    vm.createTask(groupId, title, start, end) { onCreated(it) }
                    onDismiss()
                },
                enabled = title.isNotBlank() && groups.any { it.id == groupId },
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
            ) { Text("Créer la tâche", style = MaterialTheme.typography.titleSmall) }
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(groups.size) { if (groups.none { it.id == groupId }) groupId = groups.lastOrNull()?.id ?: 0L }
    if (pickStart) DayPickerDialog(start, { pickStart = false }, { start = it; if (end < it) end = it }, "Date de début")
    if (pickEnd) DayPickerDialog(end, { pickEnd = false }, { end = it; if (start > it) start = it }, "Date de fin")
    if (newGroup) GroupEditorDialog(vm, null) { newGroup = false }
}
