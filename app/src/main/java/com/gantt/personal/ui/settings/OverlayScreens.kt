package com.gantt.personal.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gantt.personal.domain.Dates
import com.gantt.personal.domain.GroupPalette
import com.gantt.personal.domain.StatusRules
import com.gantt.personal.io.BackupInfo
import com.gantt.personal.io.ImportPreview
import com.gantt.personal.io.ImportedTask
import com.gantt.personal.io.ResolvedGroup
import com.gantt.personal.io.ResolvedTask
import com.gantt.personal.ui.MainViewModel
import com.gantt.personal.ui.components.DayPickerDialog
import com.gantt.personal.ui.theme.LocalGanttColors
import java.text.DateFormat
import java.util.Date

@Composable
private fun OverlayTopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Retour") }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

// ============================================================================ Prévisualisation d'import

private data class Fix(val include: Boolean = true, val start: Long? = null, val end: Long? = null)

/**
 * Prévisualisation avant validation : groupes et tâches reconnus, dates invalides à corriger
 * (aucune date n'est choisie arbitrairement), lignes ignorées.
 */
@Composable
fun ImportPreviewScreen(vm: MainViewModel, preview: ImportPreview, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val c = LocalGanttColors.current
    val planning by vm.planning.collectAsState()
    val fixes = remember(preview) { mutableStateMapOf<Int, Fix>() }
    var updateExisting by remember { mutableStateOf(true) }
    var showIgnored by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf<Pair<ImportedTask, Boolean>?>(null) } // (tâche, true = début)

    fun fix(t: ImportedTask) = fixes[t.rowNumber] ?: Fix()
    fun startOf(t: ImportedTask) = fix(t).start ?: t.start.day
    fun endOf(t: ImportedTask) = fix(t).end ?: t.end.day
    fun problem(t: ImportedTask): String? {
        val s = startOf(t); val e = endOf(t)
        return when {
            s == null -> fix(t).start?.let { null } ?: t.start.error ?: "Date de début manquante."
            e == null -> fix(t).end?.let { null } ?: t.end.error ?: "Date de fin manquante."
            e < s -> "La fin est antérieure au début."
            else -> null
        }
    }

    val existingKeys = remember(planning) {
        planning.tasks.map { t -> vm.importKey(planning.groupById[t.groupId]?.name.orEmpty()) + "|" + vm.importKey(t.title) }.toSet()
    }
    val all = preview.groups.flatMap { g -> g.tasks.map { g to it } }
    val included = all.filter { fix(it.second).include }
    val blocking = included.count { problem(it.second) != null }
    val duplicates = all.count { (g, t) -> (vm.importKey(g.name) + "|" + vm.importKey(t.title)) in existingKeys }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        OverlayTopBar("Prévisualisation de l'import", onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Feuille « ${preview.sheetName} »", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${preview.groups.size} groupes · ${preview.taskCount} tâches", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        if (blocking > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.ErrorOutline, null, tint = c.late, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("$blocking date(s) à corriger avant l'import", color = c.late, style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.CheckCircle, null, tint = c.done, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Toutes les dates sont valides", color = c.done, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (duplicates > 0) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "$duplicates tâche(s) existent déjà dans l'application : elles ne seront pas dupliquées.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Mettre à jour leurs dates et avancement", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Switch(checked = updateExisting, onCheckedChange = { updateExisting = it })
                            }
                        }
                    }
                }
            }
            preview.groups.forEachIndexed { gi, g ->
                item(key = "g$gi") {
                    Row(Modifier.padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(GroupPalette.forIndex(gi))))
                        Spacer(Modifier.width(10.dp))
                        Text(g.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text("ligne ${g.rowNumber}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(g.tasks, key = { "t${it.rowNumber}" }) { t ->
                    val f = fix(t)
                    val prob = if (f.include) problem(t) else null
                    val warnings = listOfNotNull(
                        t.start.warning.takeIf { f.start == null }, t.end.warning.takeIf { f.end == null }, t.progressWarning,
                    ).filter { !it.startsWith("Date saisie en texte") || prob == null }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (prob != null) c.late.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    ) {
                        Row(Modifier.padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 10.dp)) {
                            Checkbox(checked = f.include, onCheckedChange = { fixes[t.rowNumber] = f.copy(include = it) })
                            Column(Modifier.weight(1f).padding(top = 8.dp)) {
                                Text(t.title, style = MaterialTheme.typography.bodyLarge)
                                val s = startOf(t); val e = endOf(t)
                                Text(
                                    "${s?.let { Dates.short(it) } ?: "début ?"} → ${e?.let { Dates.short(it) } ?: "fin ?"} · ${t.progress} %",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text("Ligne ${t.rowNumber}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (prob != null) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(prob, style = MaterialTheme.typography.bodySmall, color = c.late)
                                    Row {
                                        if (s == null || (e != null && e < s)) TextButton(onClick = { pick = t to true }) { Text("Corriger le début") }
                                        if (e == null || (s != null && e < s)) TextButton(onClick = { pick = t to false }) { Text("Corriger la fin") }
                                    }
                                }
                                warnings.forEach { w ->
                                    Row(Modifier.padding(top = 4.dp)) {
                                        Icon(Icons.Outlined.Info, null, Modifier.size(14.dp).padding(top = 2.dp), tint = c.warning)
                                        Spacer(Modifier.width(4.dp))
                                        Text(w, style = MaterialTheme.typography.labelSmall, color = c.warning)
                                    }
                                }
                                if (prob == null && (f.start != null || f.end != null)) {
                                    Text("Date corrigée manuellement", style = MaterialTheme.typography.labelSmall, color = c.done)
                                }
                            }
                        }
                    }
                }
            }
            if (preview.ignored.isNotEmpty()) {
                item {
                    TextButton(onClick = { showIgnored = !showIgnored }, modifier = Modifier.padding(top = 12.dp)) {
                        Text("${preview.ignored.size} ligne(s) ignorée(s) ${if (showIgnored) "▲" else "▼"}")
                    }
                }
                if (showIgnored) items(preview.ignored, key = { "i${it.rowNumber}" }) { r ->
                    Text(
                        "Ligne ${r.rowNumber} · ${r.reason} : « ${r.text.take(80)} »",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 3.dp, horizontal = 12.dp),
                    )
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack, shape = RoundedCornerShape(14.dp)) { Text("Annuler") }
            Spacer(Modifier.width(12.dp))
            Button(
                onClick = {
                    val groups = preview.groups.map { g ->
                        ResolvedGroup(g.name, g.tasks.filter { fix(it).include && problem(it) == null }.map { t ->
                            ResolvedTask(t.title, t.progress, startOf(t)!!, endOf(t)!!)
                        })
                    }.filter { it.tasks.isNotEmpty() }
                    vm.applyImport(groups, updateExisting)
                },
                enabled = blocking == 0 && included.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("btn_confirm_import"),
            ) { Text(if (blocking > 0) "$blocking date(s) à corriger" else "Importer ${included.size} tâche(s)") }
        }
    }

    pick?.let { (t, isStart) ->
        val initial = (if (isStart) startOf(t) ?: endOf(t) else endOf(t) ?: startOf(t)) ?: StatusRules.today()
        DayPickerDialog(initial, { pick = null }, { d ->
            val f = fix(t)
            fixes[t.rowNumber] = if (isStart) f.copy(start = d) else f.copy(end = d)
        }, title = if (isStart) "Début de « ${t.title.take(30)} »" else "Fin de « ${t.title.take(30)} »")
    }
}

// ============================================================================ Archives

@Composable
fun ArchivesScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val planning by vm.planning.collectAsState()
    val groups = planning.groups.filter { it.archived }
    val tasks = planning.tasks.filter { it.archived }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        OverlayTopBar("Archives", onBack)
        if (groups.isEmpty() && tasks.isEmpty()) {
            Text("Aucun élément archivé.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            if (groups.isNotEmpty()) item { Text("Groupes", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 8.dp)) }
            items(groups, key = { "g${it.id}" }) { g ->
                ArchivedRow(g.name, "${planning.tasksByGroup[g.id]?.size ?: 0} tâche(s)", Color(g.color), onRestore = { vm.archiveGroup(g.id, false) }, onDelete = { vm.deleteGroup(g.id, null) })
            }
            if (tasks.isNotEmpty()) item { Text("Tâches", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)) }
            items(tasks, key = { "t${it.id}" }) { t ->
                val g = planning.groupById[t.groupId]
                ArchivedRow(t.title, "${g?.name.orEmpty()} · ${Dates.range(t.startDay, t.endDay)}", Color(t.color ?: g?.color ?: 0xFF94A3B8), onRestore = { vm.archiveTask(t.id, false) }, onDelete = { vm.deleteTask(t.id) })
            }
        }
    }
}

@Composable
private fun ArchivedRow(title: String, subtitle: String, color: Color, onRestore: () -> Unit, onDelete: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onRestore) { Icon(Icons.Outlined.Unarchive, "Restaurer") }
        IconButton(onClick = { confirm = true }) { Icon(Icons.Outlined.Delete, "Supprimer", tint = MaterialTheme.colorScheme.error) }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Supprimer définitivement ?") },
        text = { Text("« $title » sera supprimé. Vous pourrez annuler juste après.") },
        confirmButton = { TextButton(onClick = { confirm = false; onDelete() }) { Text("Supprimer", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Annuler") } },
    )
}

// ============================================================================ Sauvegardes locales

@Composable
fun BackupsScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var list by remember { mutableStateOf(vm.backups.list()) }
    var confirm by remember { mutableStateOf<BackupInfo?>(null) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        OverlayTopBar("Sauvegardes de sécurité", onBack)
        Text(
            "Gantt crée automatiquement une sauvegarde chaque jour, ainsi qu'avant chaque importation, restauration ou suppression de groupe. Les 20 plus récentes sont conservées sur le téléphone.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp),
        )
        if (list.isEmpty()) Text("Aucune sauvegarde pour l'instant.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            items(list, key = { it.file.name }) { b ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { confirm = b }.padding(vertical = 10.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(b.label, style = MaterialTheme.typography.bodyLarge)
                        Text("${fmt.format(Date(b.timestamp))} · ${b.sizeBytes / 1024 + 1} Ko", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { confirm = b }) { Text("Restaurer") }
                }
            }
        }
    }
    confirm?.let { b ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Restaurer cette sauvegarde ?") },
            text = { Text("Les données actuelles seront remplacées par celles du ${fmt.format(Date(b.timestamp))}. L'état actuel est sauvegardé au préalable.") },
            confirmButton = { TextButton(onClick = { vm.restoreLocal(b); confirm = null; list = vm.backups.list() }) { Text("Restaurer") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Annuler") } },
        )
    }
}
