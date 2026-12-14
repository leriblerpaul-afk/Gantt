package com.gantt.personal.ui.theme

import android.app.Activity
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.gantt.personal.data.prefs.ThemeMode

object Brand {
    val Indigo = Color(0xFF6366F1)
    val DeepBlue = Color(0xFF334FBC)
    val Teal = Color(0xFF14B8A6)
    val Success = Color(0xFF22C55E)
    val Amber = Color(0xFFF59E0B)
    val Red = Color(0xFFEF4444)
    val LightBg = Color(0xFFF8FAFC)
    val Ink = Color(0xFF0F172A)
    val Slate = Color(0xFF64748B)
}

/** Couleurs propres au diagramme et aux statuts, déclinées en clair et en sombre. */
@Immutable
data class GanttColors(
    val canvas: Color,
    val header: Color,
    val headerText: Color,
    val headerSubText: Color,
    val labelColumn: Color,
    val gridLine: Color,
    val gridLineStrong: Color,
    val weekend: Color,
    val today: Color,
    val rowStripe: Color,
    val groupRow: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val late: Color,
    val done: Color,
    val warning: Color,
    val blocked: Color,
    val upcoming: Color,
    val inProgress: Color,
    val selection: Color,
    val markerRing: Color,
    val isDark: Boolean,
)

private val LightGantt = GanttColors(
    canvas = Color(0xFFFFFFFF),
    header = Color(0xFFF8FAFC),
    headerText = Color(0xFF0F172A),
    headerSubText = Color(0xFF64748B),
    labelColumn = Color(0xFFFFFFFF),
    gridLine = Color(0xFFEEF2F7),
    gridLineStrong = Color(0xFFDDE3EC),
    weekend = Color(0xFFF5F7FA),
    today = Brand.Indigo,
    rowStripe = Color(0xFFFAFBFD),
    groupRow = Color(0xFFF4F6FB),
    textPrimary = Brand.Ink,
    textSecondary = Brand.Slate,
    late = Color(0xFFDC4A4A),
    done = Color(0xFF16A34A),
    warning = Color(0xFFD97706),
    blocked = Color(0xFFD97706),
    upcoming = Color(0xFF64748B),
    inProgress = Brand.DeepBlue,
    selection = Color(0x226366F1),
    markerRing = Color.White,
    isDark = false,
)

private val DarkGantt = GanttColors(
    canvas = Color(0xFF0F1424),
    header = Color(0xFF131A2D),
    headerText = Color(0xFFE2E8F0),
    headerSubText = Color(0xFF94A3B8),
    labelColumn = Color(0xFF0F1424),
    gridLine = Color(0xFF1B2338),
    gridLineStrong = Color(0xFF263049),
    weekend = Color(0xFF121A2C),
    today = Color(0xFF818CF8),
    rowStripe = Color(0xFF111729),
    groupRow = Color(0xFF151C31),
    textPrimary = Color(0xFFE2E8F0),
    textSecondary = Color(0xFF94A3B8),
    late = Color(0xFFF87171),
    done = Color(0xFF4ADE80),
    warning = Color(0xFFFBBF24),
    blocked = Color(0xFFFBBF24),
    upcoming = Color(0xFF94A3B8),
    inProgress = Color(0xFF818CF8),
    selection = Color(0x33818CF8),
    markerRing = Color(0xFF0F1424),
    isDark = true,
)

val LocalGanttColors = staticCompositionLocalOf { LightGantt }
/** true si l'utilisateur a désactivé les animations dans les réglages système. */
val LocalReduceMotion = staticCompositionLocalOf { false }

private val LightScheme: ColorScheme = lightColorScheme(
    primary = Brand.Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Brand.DeepBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBE4FF),
    onSecondaryContainer = Color(0xFF14215A),
    tertiary = Brand.Teal,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCCFBF1),
    onTertiaryContainer = Color(0xFF053B35),
    error = Brand.Red,
    background = Brand.LightBg,
    onBackground = Brand.Ink,
    surface = Color.White,
    onSurface = Brand.Ink,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Brand.Slate,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFBFD),
    surfaceContainer = Color(0xFFF4F6FA),
    surfaceContainerHigh = Color(0xFFEEF1F6),
    surfaceContainerHighest = Color(0xFFE7EBF2),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    inverseSurface = Color(0xFF1E293B),
    inverseOnSurface = Color(0xFFF1F5F9),
    inversePrimary = Color(0xFFA5B4FC),
    scrim = Color(0xFF0F172A),
)

private val DarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF818CF8),
    onPrimary = Color(0xFF0B1020),
    primaryContainer = Color(0xFF2E3270),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF8DA2F5),
    onSecondary = Color(0xFF0B1020),
    secondaryContainer = Color(0xFF243266),
    onSecondaryContainer = Color(0xFFDBE4FF),
    tertiary = Color(0xFF2DD4BF),
    onTertiary = Color(0xFF042F2A),
    tertiaryContainer = Color(0xFF0F4A44),
    onTertiaryContainer = Color(0xFFCCFBF1),
    error = Color(0xFFF87171),
    background = Color(0xFF0B1020),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF0F1424),
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF1A2236),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF0B1020),
    surfaceContainerLow = Color(0xFF111729),
    surfaceContainer = Color(0xFF151C30),
    surfaceContainerHigh = Color(0xFF1A2238),
    surfaceContainerHighest = Color(0xFF212A42),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1E293B),
    inverseSurface = Color(0xFFE2E8F0),
    inverseOnSurface = Color(0xFF0F172A),
    inversePrimary = Brand.Indigo,
    scrim = Color.Black,
)

val GanttShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun GanttTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val ctrl = WindowCompat.getInsetsController(window, view)
            ctrl.isAppearanceLightStatusBars = !dark
            ctrl.isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(
        LocalGanttColors provides if (dark) DarkGantt else LightGantt,
        LocalReduceMotion provides reduceMotion,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = GanttTypography,
            shapes = GanttShapes,
            content = content,
        )
    }
}
