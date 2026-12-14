package com.gantt.personal.ui.sheet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gantt.personal.data.db.AnnotationEntity
import com.gantt.personal.domain.AnnotationType
import com.gantt.personal.domain.Dates
import com.gantt.personal.domain.StatusRules
import com.gantt.personal.ui.AnnotationTarget
import com.gantt.personal.ui.MainViewModel
import com.gantt.personal.ui.components.DayPickerDialog
import com.gantt.personal.ui.components.annotationIcon

/**
 * Ajout ou modification d'un point d'avancement. Ajout en quelques secondes : la date du jour
 * est pré-remplie, seul le titre (ou le commentaire) est nécessaire.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnnotationEditorSheet(vm: MainViewModel, target: AnnotationTarget, onDismiss: () -> Unit) {
    val planning by vm.planning.collectAsState()
    val task = planning.taskById[target.taskId] ?: run { LaunchedEffect(Unit) { onDismiss() }; return }
    val existing = target.annotation
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var day by remember { mutableLongStateOf(existing?.day ?: StatusRules.today()) }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var comment by remember { mutableStateOf(existing?.comment.orEmpty()) }
    var type by remember { mutableStateOf(AnnotationType.fromCode(existing?.type)) }
    var updateProgress by remember { mutableStateOf(existing?.progress != null) }
    var progress by remember { mutableIntStateOf(existing?.progress ?: task.progress) }
    var pickDate by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    fun save() {
        val t = title.trim().ifBlank { comment.trim().lineSequence().firstOrNull().orEmpty().take(80) }
        if (t.isBlank()) return
        vm.saveAnnotation(
            AnnotationEntity(
                id = existing?.id ?: 0, taskId = task.id, day = day, title = t, comment = comment.trim(),
                type = type?.code, progress = if (updateProgress) progress else null,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            ),
        )
        onDismiss()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (existing == null) "Point d'avancement" else "Modifier le point d'avancement",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(task.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (existing != null) {
                    IconButton(onClick = { vm.deleteAnnotation(existing); onDismiss() }) {
                        Icon(Icons.Outlined.Delete, "Supprimer", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            AssistChip(
                onClick = { pickDate = true },
                label = { Text(Dates.full(day) + if (day == StatusRules.today()) " · aujourd'hui" else "") },
                leadingIcon = { Icon(Icons.Outlined.Event, null, Modifier.size(18.dp)) },
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                label = { Text("Titre court") },
                placeholder = { Text("Ex. M. Dupont rencontré, favorable") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("annotation_title"),
                shape = RoundedCornerShape(12.dp),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = comment, onValueChange = { comment = it },
                label = { Text("Commentaire (facultatif)") },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text("Type (facultatif)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnnotationType.entries.forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = { type = if (type == t) null else t },
                        label = { Text(t.label) },
                        leadingIcon = { Icon(annotationIcon(t), null, Modifier.size(16.dp)) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Mettre à jour l'avancement", style = MaterialTheme.typography.bodyLarge)
                    Text("Actuellement ${task.progress} %", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = updateProgress, onCheckedChange = { updateProgress = it })
            }
            AnimatedVisibility(updateProgress) {
                Column(Modifier.padding(top = 8.dp)) {
                    ProgressEditor(progress, Color(task.color ?: planning.groupById[task.groupId]?.color ?: 0xFF6366F1)) { progress = it }
                }
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { save() },
                enabled = title.isNotBlank() || comment.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("annotation_save").height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Enregistrer", style = MaterialTheme.typography.titleSmall) }
            Spacer(Modifier.width(1.dp))
        }
    }
    if (existing == null) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    if (pickDate) DayPickerDialog(day, { pickDate = false }, { day = it }, title = "Date du point d'avancement")
}
