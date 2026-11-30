package app.budgettracker.android.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark"), BLACK("Black") }

/** Accent colors: a deeper shade for light backgrounds and a brighter one for dark. */
enum class Accent(val label: String, val light: Color, val dark: Color) {
    VIOLET("Violet", Color(0xFF6C5CE7), Color(0xFF8B7CFF)),
    SKY("Sky blue", Color(0xFF1F7AE0), Color(0xFF4DA3FF)),
    GOLD("Gold", Color(0xFFA8700F), Color(0xFFF5B83D)),
    PINK("Pink", Color(0xFFD63F7F), Color(0xFFFF5FA2)),
    TEAL("Teal", Color(0xFF0B5D63), Color(0xFF53B5AE)),
}

/**
 * The appearance chosen on this phone (Settings → Appearance). Kept on the device, not in the cloud,
 * so the sign-in screen and the widget can use it before anything loads.
 */
object Appearance {
    private const val PREFS = "appearance"
    var mode by mutableStateOf(ThemeMode.SYSTEM)
        private set
    var accent by mutableStateOf(Accent.VIOLET)
        private set

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        mode = runCatching { ThemeMode.valueOf(p.getString("mode", null)!!) }.getOrDefault(ThemeMode.SYSTEM)
        accent = runCatching { Accent.valueOf(p.getString("accent", null)!!) }.getOrDefault(Accent.VIOLET)
    }

    fun set(context: Context, mode: ThemeMode = this.mode, accent: Accent = this.accent) {
        this.mode = mode
        this.accent = accent
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("mode", mode.name).putString("accent", accent.name).apply()
    }

    /** For the widget, which reads it outside of Compose. */
    fun storedAccent(context: Context): Accent = runCatching {
        Accent.valueOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("accent", null)!!)
    }.getOrDefault(Accent.VIOLET)
}

val Warn = Color(0xFFC4361B)
val WarnDark = Color(0xFFFF7A5C)

/** "Getting close to a limit" color: amber, or orange when the accent itself is gold. */
val LocalCaution = staticCompositionLocalOf { Color(0xFFC08A1E) }

private val White = Color.White
private val Black = Color.Black

private fun lightScheme(a: Accent): ColorScheme {
    val bg = White
    val variant = Color(0xFFF1F1F4)
    return lightColorScheme(
        primary = a.light, onPrimary = White,
        primaryContainer = lerp(bg, a.light, 0.13f), onPrimaryContainer = lerp(a.light, Black, 0.55f),
        secondaryContainer = lerp(bg, a.light, 0.28f), onSecondaryContainer = lerp(a.light, Black, 0.55f),
        background = bg, surface = bg, onBackground = Color(0xFF141416), onSurface = Color(0xFF141416),
        surfaceVariant = variant, onSurfaceVariant = Color(0xFF5D6068),
        surfaceContainerLowest = bg, surfaceContainerLow = Color(0xFFF8F8FA), surfaceContainer = Color(0xFFF4F4F6),
        surfaceContainerHigh = Color(0xFFEEEEF1), surfaceContainerHighest = Color(0xFFE8E8EC),
        error = Warn, outline = Color(0xFFB9BAC0), outlineVariant = Color(0xFFE2E2E6),
    )
}

private fun darkScheme(a: Accent, black: Boolean): ColorScheme {
    val bg = if (black) Black else Color(0xFF121214)
    fun up(step: Float) = lerp(bg, White, step)
    return darkColorScheme(
        primary = a.dark, onPrimary = Color(0xFF111111),
        primaryContainer = lerp(bg, a.dark, if (black) 0.20f else 0.24f), onPrimaryContainer = White,
        secondaryContainer = lerp(bg, a.dark, 0.35f), onSecondaryContainer = White,
        background = bg, surface = bg, onBackground = Color(0xFFEDEDF0), onSurface = Color(0xFFEDEDF0),
        surfaceVariant = up(0.07f), onSurfaceVariant = Color(0xFFA2A3AB),
        surfaceContainerLowest = bg, surfaceContainerLow = up(0.03f), surfaceContainer = up(0.05f),
        surfaceContainerHigh = up(0.08f), surfaceContainerHighest = up(0.11f),
        error = WarnDark, outline = up(0.30f), outlineVariant = up(0.12f),
    )
}

/** True when the chosen mode (or the phone, for System) is dark. */
@Composable
fun isDarkAppearance(): Boolean = when (Appearance.mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK, ThemeMode.BLACK -> true
}

@Composable
fun BudgetTheme(content: @Composable () -> Unit) {
    val a = Appearance.accent
    val dark = isDarkAppearance()
    val scheme = if (!dark) lightScheme(a) else darkScheme(a, black = Appearance.mode == ThemeMode.BLACK)
    val caution = when {
        a == Accent.GOLD -> if (dark) Color(0xFFFF8A3D) else Color(0xFFD4621A)
        dark -> Color(0xFFE0A33A)
        else -> Color(0xFFC08A1E)
    }
    CompositionLocalProvider(LocalCaution provides caution) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
