package app.budgettracker.android.ui

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark"), BLACK("Black") }

/** Preset accents: a deeper shade for light backgrounds and a brighter one for dark. CUSTOM uses the picked color. */
enum class Accent(val label: String, val light: Color, val dark: Color) {
    VIOLET("Violet", Color(0xFF6C5CE7), Color(0xFF8B7CFF)),
    SKY("Sky blue", Color(0xFF1F7AE0), Color(0xFF4DA3FF)),
    GOLD("Gold", Color(0xFFA8700F), Color(0xFFF5B83D)),
    PINK("Pink", Color(0xFFD63F7F), Color(0xFFFF5FA2)),
    TEAL("Teal", Color(0xFF0B5D63), Color(0xFF53B5AE)),
    CUSTOM("Custom", Color(0xFF6C5CE7), Color(0xFF8B7CFF));

    companion object {
        val presets = entries.filter { it != CUSTOM }
    }
}

data class Shades(val light: Color, val dark: Color)

private fun hsvOf(c: Color): FloatArray = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }

/**
 * Turns any picked color into two usable shades: a deeper one that reads on white and a brighter one
 * that shows up on black. Near-black or washed-out picks get lifted so buttons never disappear.
 */
fun shadesFor(c: Color): Shades {
    val (h, s, v) = hsvOf(c).let { Triple(it[0], it[1], it[2]) }
    val grey = s < 0.12f
    val dark = Color.hsv(h, s.coerceAtMost(0.85f), v.coerceAtLeast(if (grey) 0.82f else 0.78f))
    val light = Color.hsv(h, if (grey) s else s.coerceAtLeast(0.55f), v.coerceIn(0.32f, 0.62f))
    return Shades(light, dark)
}

/** The appearance chosen on this phone (Settings → Appearance), kept on the device. */
object Appearance {
    private const val PREFS = "appearance"
    var mode by mutableStateOf(ThemeMode.SYSTEM)
        private set
    var accent by mutableStateOf(Accent.VIOLET)
        private set
    /** The last color picked in the custom picker (kept even when a preset is selected). */
    var custom by mutableStateOf(Color(0xFF8B7CFF))
        private set

    fun shades(): Shades = if (accent == Accent.CUSTOM) shadesFor(custom) else Shades(accent.light, accent.dark)

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        mode = runCatching { ThemeMode.valueOf(p.getString("mode", null)!!) }.getOrDefault(ThemeMode.SYSTEM)
        accent = runCatching { Accent.valueOf(p.getString("accent", null)!!) }.getOrDefault(Accent.VIOLET)
        if (p.contains("custom")) custom = Color(p.getInt("custom", 0))
    }

    fun set(context: Context, mode: ThemeMode = this.mode, accent: Accent = this.accent, custom: Color = this.custom) {
        this.mode = mode
        this.accent = accent
        this.custom = custom
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("mode", mode.name).putString("accent", accent.name).putInt("custom", custom.toArgb())
            .apply()
    }

    /** The bright shade, for the widget (which always draws on black). Read outside of Compose. */
    fun storedDarkShade(context: Context): Color {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val a = runCatching { Accent.valueOf(p.getString("accent", null)!!) }.getOrDefault(Accent.VIOLET)
        return if (a == Accent.CUSTOM && p.contains("custom")) shadesFor(Color(p.getInt("custom", 0))).dark else a.dark
    }
}

val Warn = Color(0xFFC4361B)
val WarnDark = Color(0xFFFF7A5C)

/** "Getting close to a limit" color. */
val LocalCaution = staticCompositionLocalOf { Color(0xFFC08A1E) }

private val White = Color.White
private val Black = Color.Black

/** Black text on bright accents, white text on deep ones. */
private fun onColor(c: Color) = if (c.luminance() > 0.42f) Color(0xFF111111) else White

private fun hueDistance(a: Float, b: Float): Float { val d = kotlin.math.abs(a - b) % 360f; return if (d > 180f) 360f - d else d }

private fun lightScheme(p: Color, error: Color): ColorScheme {
    val bg = Color(0xFFF4F4F7) // soft grey page; cards are white (see cardColor)
    return lightColorScheme(
        primary = p, onPrimary = onColor(p),
        primaryContainer = lerp(bg, p, 0.13f), onPrimaryContainer = lerp(p, Black, 0.55f),
        secondaryContainer = lerp(bg, p, 0.28f), onSecondaryContainer = lerp(p, Black, 0.55f),
        background = bg, surface = bg, onBackground = Color(0xFF141416), onSurface = Color(0xFF141416),
        surfaceVariant = Color(0xFFECECF1), onSurfaceVariant = Color(0xFF5D6068),
        surfaceContainerLowest = White, surfaceContainerLow = Color(0xFFFAFAFC), surfaceContainer = Color(0xFFF0F0F3),
        surfaceContainerHigh = Color(0xFFEEEEF1), surfaceContainerHighest = Color(0xFFE8E8EC),
        error = error, outline = Color(0xFFB9BAC0), outlineVariant = Color(0xFFE2E2E6),
    )
}

private fun darkScheme(p: Color, black: Boolean, error: Color): ColorScheme {
    val bg = if (black) Black else Color(0xFF121214)
    fun up(step: Float) = lerp(bg, White, step)
    return darkColorScheme(
        primary = p, onPrimary = onColor(p),
        primaryContainer = lerp(bg, p, if (black) 0.20f else 0.24f), onPrimaryContainer = White,
        secondaryContainer = lerp(bg, p, 0.35f), onSecondaryContainer = White,
        background = bg, surface = bg, onBackground = Color(0xFFEDEDF0), onSurface = Color(0xFFEDEDF0),
        surfaceVariant = up(0.07f), onSurfaceVariant = Color(0xFFA2A3AB),
        surfaceContainerLowest = bg, surfaceContainerLow = up(0.03f), surfaceContainer = up(0.05f),
        surfaceContainerHigh = up(0.08f), surfaceContainerHighest = up(0.11f),
        error = error, outline = up(0.30f), outlineVariant = up(0.12f),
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
    val dark = isDarkAppearance()
    val shades = Appearance.shades()
    // the accent glides to its new color instead of snapping
    val primary by animateColorAsState(if (dark) shades.dark else shades.light, tween(380), label = "accent")
    val hue = hsvOf(if (dark) shades.dark else shades.light)[0]
    val sat = hsvOf(shades.dark)[1]
    val warm = sat > 0.3f
    // keep warnings distinguishable from the accent: red accent → magenta "over", amber accent → orange "close"
    val error = when {
        warm && hueDistance(hue, 8f) < 22f -> if (dark) Color(0xFFE06BFF) else Color(0xFF9C27B0)
        dark -> WarnDark
        else -> Warn
    }
    val caution = when {
        warm && hueDistance(hue, 42f) < 26f -> if (dark) Color(0xFFFF8A3D) else Color(0xFFD4621A)
        dark -> Color(0xFFE0A33A)
        else -> Color(0xFFC08A1E)
    }
    val scheme = if (!dark) lightScheme(primary, error) else darkScheme(primary, Appearance.mode == ThemeMode.BLACK, error)
    CompositionLocalProvider(LocalCaution provides caution) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
