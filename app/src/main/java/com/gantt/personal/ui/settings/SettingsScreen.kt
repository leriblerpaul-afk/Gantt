package com.gantt.personal.ui.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gantt.personal.BuildConfig
import com.gantt.personal.data.prefs.ThemeMode

import com.gantt.personal.ui.MainViewModel
import com.gantt.personal.ui.Overlay
import com.gantt.personal.ui.components.SectionTitle
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onImportExcel: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmRestore by remember { mutableStateOf<android.net.Uri?>(null) }
    var pdf by remember { mutableStateOf(false) }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.exportJson(it) }
    }
    val exportXlsx = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    ) { uri -> uri?.let { vm.exportXlsx(it) } }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { confirmRestore = it } }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) vm.message("Autorisation refusée : les rappels ne pourront pas s'afficher.")
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = 32.dp),
    ) {
        Text("Paramètres", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 4.dp))

        SectionTitle("Apparence", Modifier.padding(start = 4.dp))
        Card {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.DarkMode, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(14.dp))
                Text("Thème", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                ThemeMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = (settings?.theme ?: ThemeMode.SYSTEM) == m,
                        onClick = { vm.setTheme(m) },
                        shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                    ) { Text(m.label) }
                }
            }
            ToggleRow(Icons.Outlined.VisibilityOff, "Masquer les tâches terminées", "Dans la liste et dans le diagramme", settings?.hideCompleted == true) { vm.setHideCompleted(it) }
        }

        SectionTitle("Importation", Modifier.padding(start = 4.dp))
        Card {
            ActionRow(Icons.Outlined.FileUpload, "Importer un fichier Excel (.xlsx)", "Planning existant, avec prévisualisation", Modifier.testTag("btn_import_xlsx"), onImportExcel)
        }

        SectionTitle("Sauvegarde et exportation", Modifier.padding(start = 4.dp))
        Card {
            ActionRow(Icons.Outlined.Download, "Exporter une sauvegarde complète (JSON)", "Groupes, tâches, annotations et historique") {
                exportJson.launch(vm.backups.suggestedName("json"))
            }
            ActionRow(Icons.Outlined.Share, "Partager une sauvegarde", "Pour la conserver ou la transférer sur un autre téléphone") {
                scope.launch {
                    try {
                        val uri = vm.shareJson()
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(send, "Partager la sauvegarde Gantt"))
                    } catch (e: Exception) {
                        vm.message("Partage impossible : ${e.message}")
                    }
                }
            }
            ActionRow(Icons.Outlined.Restore, "Restaurer une sauvegarde (JSON)", "Remplace les données actuelles (sauvegardées au préalable)") {
                restore.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*"))
            }
            ActionRow(Icons.Outlined.TableChart, "Exporter en Excel (.xlsx)", "Feuilles Tâches, Groupes, Annotations, Historique") {
                exportXlsx.launch(vm.backups.suggestedName("xlsx").replace("sauvegarde", "planning"))
            }
            ActionRow(Icons.Outlined.PictureAsPdf, "Exporter le diagramme en PDF", "Choix de la période et des groupes") { pdf = true }
            ActionRow(Icons.Outlined.Backup, "Sauvegardes de sécurité", "Créées automatiquement chaque jour et avant les opérations importantes") {
                vm.overlay = Overlay.Backups
            }
        }

        SectionTitle("Rappels (facultatifs)", Modifier.padding(start = 4.dp))
        Card {
            ToggleRow(
                Icons.Outlined.NotificationsActive, "Rappels d'échéance",
                "Une notification de synthèse le matin, uniquement s'il y a des échéances", settings?.remindersEnabled == true,
            ) { on ->
                if (on && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                vm.setRemindersEnabled(on)
            }
            if (settings?.remindersEnabled == true) {
                Row(Modifier.padding(start = 54.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Prévenir", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    listOf(1, 2, 3, 7).forEach { d ->
                        val sel = settings?.reminderDaysBefore == d
                        TextButton(onClick = { vm.setReminderDays(d) }) {
                            Text("$d j", color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            ToggleRow(Icons.Outlined.Update, "Rappel hebdomadaire", "Le lundi à 9 h, pour mettre à jour le planning", settings?.weeklyReminder == true) { on ->
                if (on && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                vm.setWeeklyReminder(on)
            }
        }

        SectionTitle("Archives", Modifier.padding(start = 4.dp))
        Card {
            ActionRow(Icons.Outlined.Archive, "Groupes et tâches archivés", "Consulter, restaurer ou supprimer") { vm.overlay = Overlay.Archives }
        }

        SectionTitle("À propos", Modifier.padding(start = 4.dp))
        Card {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.CloudOff, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Gantt ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Fonctionne entièrement hors connexion. Vos données restent sur ce téléphone : aucun compte, aucun serveur, aucun abonnement.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    confirmRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text("Restaurer cette sauvegarde ?") },
            text = { Text("Les données actuelles seront remplacées. Une sauvegarde de sécurité de l'état actuel est créée automatiquement avant la restauration.") },
            confirmButton = { TextButton(onClick = { vm.restoreFromUri(uri); confirmRestore = null }) { Text("Restaurer") } },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("Annuler") } },
        )
    }
    if (pdf) PdfExportDialog(vm) { pdf = false }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) { content() }
    }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ToggleRow(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(1.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
