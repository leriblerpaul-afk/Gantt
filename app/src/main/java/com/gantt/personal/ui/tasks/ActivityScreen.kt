package com.gantt.personal.ui.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gantt.personal.data.db.EventKind
import com.gantt.personal.domain.AnnotationType
import com.gantt.personal.domain.Dates
import com.gantt.personal.ui.MainViewModel
import com.gantt.personal.ui.components.AnnotationTypeIcon
import com.gantt.personal.ui.sheet.eventText

private data class ActivityEntry(val day: Long, val ts: Long, val taskId: Long, val title: String, val detail: String, val type: AnnotationType?, val isNote: Boolean)

/** Activité récente de l'ensemble des projets (vue secondaire accessible depuis l'onglet Tâches). */
@Composable
fun ActivityScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val planning by vm.planning.collectAsState()
    val entries = remember(planning) {
        val notes = planning.annotationsByTask.values.flatten().map {
            ActivityEntry(it.day, it.createdAt, it.taskId, it.title, it.comment, AnnotationType.fromCode(it.type), true)
        }
        val events = planning.eventsByTask.values.flatten().filter { it.kind != EventKind.CREATED }.map {
            ActivityEntry(it.day, it.timestamp, it.taskId, eventText(it), "", null, false)
        }
        (notes + events).sortedWith(compareByDescending<ActivityEntry> { it.day }.thenByDescending { it.ts }).take(300)
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Retour") }
            Text("Activité récente", style = MaterialTheme.typography.titleLarge)
        }
        if (entries.isEmpty()) {
            Text(
                "Aucune activité pour l'instant. Les points d'avancement et les changements apparaîtront ici.",
                Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            items(entries.size) { i ->
                val e = entries[i]
                val task = planning.taskById[e.taskId]
                val group = task?.let { planning.groupById[it.groupId] }
                val showDay = i == 0 || entries[i - 1].day != e.day
                Column {
                    if (showDay) {
                        Text(
                            Dates.full(e.day), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.openTaskId = e.taskId }.padding(vertical = 8.dp),
                    ) {
                        if (e.isNote) AnnotationTypeIcon(e.type, size = 30.dp)
                        else Spacer(Modifier.size(30.dp).padding(11.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.size(7.dp).clip(CircleShape).background(Color(group?.color ?: 0xFF94A3B8)))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    task?.title ?: "Tâche supprimée", style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(e.title, style = if (e.isNote) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium)
                            if (e.detail.isNotBlank()) Text(e.detail, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
