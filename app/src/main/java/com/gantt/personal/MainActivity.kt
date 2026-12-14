package com.gantt.personal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.gantt.personal.data.prefs.ThemeMode
import com.gantt.personal.ui.MainScreen
import com.gantt.personal.ui.MainViewModel
import com.gantt.personal.ui.theme.GanttTheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // L'écran de lancement reste affiché jusqu'au chargement des données (quelques ms).
        splash.setKeepOnScreenCondition { !vm.planning.value.loaded || vm.settings.value == null }
        enableEdgeToEdge()
        setContent {
            val settings by vm.settings.collectAsState()
            GanttTheme(settings?.theme ?: ThemeMode.SYSTEM) {
                androidx.compose.material3.Surface(
                    color = androidx.compose.material3.MaterialTheme.colorScheme.background,
                    contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
                ) { MainScreen(vm) }
            }
        }
    }
}
