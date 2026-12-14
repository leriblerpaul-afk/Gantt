package com.gantt.personal.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gantt.personal.data.repo.FullData
import com.gantt.personal.domain.Dates
import com.gantt.personal.io.PdfExporter
import com.gantt.personal.ui.MainViewModel
import com.gantt.personal.ui.components.DayPickerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Choix de la période et des groupes, puis export PDF du diagramme. */
@Composable
fun PdfExportDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val planning by vm.planning.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val groups = planning.groups.filter { !it.archived }
    val data = FullData(planning.groups, planning.tasks, planning.annotationsByTask.values.flatten(), emptyList())
    val range = remember { PdfExporter.defaultRange(data) }
    var from by remember { mutableLongStateOf(range.first) }
    var to by remember { mutableLongStateOf(range.second) }
    var selected by remember { mutableStateOf(groups.map { it.id }.toSet()) }
    var pickFrom by remember { mutableStateOf(false) }
    var pickTo by remember { mutableStateOf(false) }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { PdfExporter.export(data, selected, from, to, it) }
                        ?: error("écriture impossible")
                    val size = context.contentResolver.openInputStream(uri)?.use { it.readBytes().size } ?: 0
                    check(size > 0) { "fichier vide" }
                }
                vm.message("PDF exporté.")
            } catch (e: Exception) {
                vm.message("Export PDF impossible : ${e.message}")
            }
            onDismiss()
        } else onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Exporter en PDF") },
        text = {
            Column {
                Text("Période", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AssistChip(onClick = { pickFrom = true }, label = { Text(Dates.short(from)) })
                    Text("  →  ")
                    AssistChip(onClick = { pickTo = true }, label = { Text(Dates.short(to)) })
                }
                Spacer(Modifier.height(8.dp))
                Text("Groupes", style = MaterialTheme.typography.labelLarge)
                Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                    groups.forEach { g ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = g.id in selected, onCheckedChange = { on -> selected = if (on) selected + g.id else selected - g.id })
                            Text(g.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected.isNotEmpty() && to >= from, onClick = { create.launch("gantt-${Dates.numeric(from).replace('/', '-')}.pdf") }) { Text("Exporter") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
    if (pickFrom) DayPickerDialog(from, { pickFrom = false }, { from = it }, "Début de la période")
    if (pickTo) DayPickerDialog(to, { pickTo = false }, { to = it }, "Fin de la période")
}
