package com.gantt.personal.ui

import android.app.Activity
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewTimeline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gantt.personal.ui.planning.PlanningScreen
import com.gantt.personal.ui.settings.ArchivesScreen
import com.gantt.personal.ui.settings.BackupsScreen
import com.gantt.personal.ui.settings.ImportPreviewScreen
import com.gantt.personal.ui.settings.SettingsScreen
import com.gantt.personal.ui.sheet.AnnotationEditorSheet
import com.gantt.personal.ui.sheet.TaskSheet
import com.gantt.personal.ui.tasks.ActivityScreen
import com.gantt.personal.ui.tasks.TasksScreen
import com.gantt.personal.ui.theme.LocalReduceMotion
import kotlinx.coroutines.launch

private fun Tab.icon(): ImageVector = when (this) {
    Tab.PLANNING -> Icons.Outlined.ViewTimeline
    Tab.TASKS -> Icons.Outlined.FormatListBulleted
    Tab.SETTINGS -> Icons.Outlined.Settings
}

@Composable
fun MainScreen(vm: MainViewModel) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val importXlsx = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.openXlsxImport(it) } }
    val launchImport = {
        importXlsx.launch(
            arrayOf(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.ms-excel", "application/octet-stream", "*/*",
            ),
        )
    }

    // Messages (Snackbar) avec annulation rapide
    LaunchedEffect(Unit) {
        vm.messages.collect { m ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val r = snackbar.showSnackbar(m.text, m.actionLabel, withDismissAction = m.actionLabel == null, duration = if (m.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short)
                if (r == SnackbarResult.ActionPerformed) m.action?.invoke()
            }
        }
    }

    // Plein écran : masque les barres système
    val view = LocalView.current
    LaunchedEffect(vm.fullscreen) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        val ctrl = WindowCompat.getInsetsController(window, view)
        if (vm.fullscreen) {
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctrl.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            ctrl.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    BackHandler(enabled = vm.fullscreen) { vm.fullscreen = false }
    BackHandler(enabled = vm.editMode && !vm.fullscreen) { vm.editMode = false }
    BackHandler(enabled = vm.tab != Tab.PLANNING && vm.overlay == null && !vm.fullscreen) { vm.tab = Tab.PLANNING }

    val showNav = !vm.fullscreen
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxSize()) {
            if (landscape) {
                AnimatedVisibility(showNav) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxHeight()) {
                        Spacer(Modifier.weight(1f))
                        Tab.entries.forEach { t ->
                            NavigationRailItem(
                                selected = vm.tab == t, onClick = { vm.tab = t },
                                icon = { Icon(t.icon(), null) }, label = { Text(t.label) },
                                modifier = Modifier.testTag("tab_${t.name}"),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Box(Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = vm.tab,
                        transitionSpec = {
                            if (reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            else fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                        },
                        label = "tabs",
                    ) { tab ->
                        when (tab) {
                            Tab.PLANNING -> PlanningScreen(vm, onImportExcel = launchImport)
                            Tab.TASKS -> TasksScreen(vm)
                            Tab.SETTINGS -> SettingsScreen(vm, onImportExcel = launchImport)
                        }
                    }
                }
                if (!landscape) {
                    AnimatedVisibility(showNav) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                            Tab.entries.forEach { t ->
                                NavigationBarItem(
                                    selected = vm.tab == t, onClick = { vm.tab = t },
                                    icon = { Icon(t.icon(), null) }, label = { Text(t.label) },
                                    colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                                    modifier = Modifier.testTag("tab_${t.name}"),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Écrans secondaires
        AnimatedContent(
            targetState = vm.overlay,
            transitionSpec = {
                if (reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                else (slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(160)))
            },
            label = "overlay",
        ) { o ->
            when (o) {
                null -> Unit
                Overlay.Activity -> ActivityScreen(vm) { vm.overlay = null }
                Overlay.Archives -> ArchivesScreen(vm) { vm.overlay = null }
                Overlay.Backups -> BackupsScreen(vm) { vm.overlay = null }
                is Overlay.Import -> ImportPreviewScreen(vm, o.preview) { vm.overlay = null }
            }
        }

        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (vm.fullscreen || landscape) 8.dp else 80.dp),
        ) { data ->
            Snackbar(data, shape = RoundedCornerShape(14.dp), actionColor = MaterialTheme.colorScheme.inversePrimary)
        }

        vm.busy?.let { text ->
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                Surface(shape = RoundedCornerShape(18.dp), tonalElevation = 4.dp, shadowElevation = 8.dp) {
                    Row(Modifier.padding(horizontal = 22.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.width(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(14.dp))
                        Text(text)
                    }
                }
            }
        }
    }

    // Fiches (panneaux coulissants)
    vm.openTaskId?.let { id -> TaskSheet(vm, id) { vm.openTaskId = null } }
    vm.annotationTarget?.let { t -> AnnotationEditorSheet(vm, t) { vm.annotationTarget = null } }
}
