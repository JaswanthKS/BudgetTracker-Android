package app.budgettracker.android.ui

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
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

/**
 * Ten "altitude" skies, from sunrise at ground level to the first light of the universe.
 * [stops] is the page gradient, top to bottom. [dark] skies use light text; the others use dark text.
 * [accent] colors buttons and the home card; [widgetAccent] is the shade the black home-screen widget uses.
 */
enum class Sky(
    val label: String, val altitude: String, val stars: Boolean, val dark: Boolean,
    val stops: List<Color>, val accent: Color, val widgetAccent: Color,
) {
    SUNRISE("Sunrise", "0 m", false, false,
        listOf(Color(0xFFFEE2CE), Color(0xFFFDD2C7), Color(0xFFFCA3A4), Color(0xFFE78DA5)), Color(0xFFC2456A), Color(0xFFFF7A9A)),
    CLOUD_LINE("Cloud line", "2 km", false, false,
        listOf(Color(0xFFB7E3FB), Color(0xFFABE0FD), Color(0xFFB7CAFA), Color(0xFFE4C3EA)), Color(0xFF3C6FD8), Color(0xFF7AA7FF)),
    CRUISING("Cruising", "11 km", false, false,
        listOf(Color(0xFF64C5FC), Color(0xFF59BEFD), Color(0xFF4B9EF4), Color(0xFF3A86EB)), Color(0xFF0B3D91), Color(0xFF5AB0FF)),
    STRATOSPHERE("Stratosphere", "50 km", false, true,
        listOf(Color(0xFF6F96F0), Color(0xFF628DEC), Color(0xFF626ACE), Color(0xFF4854B7)), Color(0xFFFFB3D9), Color(0xFFFFB3D9)),
    KARMAN("Kármán line", "100 km", true, true,
        listOf(Color(0xFF21569E), Color(0xFF174A8D), Color(0xFF123E82), Color(0xFF0D306F)), Color(0xFF4DF0A8), Color(0xFF4DF0A8)),
    LOW_ORBIT("Low orbit", "400 km", true, true,
        listOf(Color(0xFF1C458E), Color(0xFF113B7D), Color(0xFF102C6A), Color(0xFF0E235E)), Color(0xFFFFB347), Color(0xFFFFB347)),
    PLEIADES("Pleiades", "444 ly", true, true,
        listOf(Color(0xFF443784), Color(0xFF322B71), Color(0xFF252266), Color(0xFF1C1B5A)), Color(0xFF9DB4FF), Color(0xFF9DB4FF)),
    ORION("Orion nebula", "1,344 ly", true, true,
        listOf(Color(0xFF5C3976), Color(0xFF4E2F6A), Color(0xFF2A1E56), Color(0xFF1D164D)), Color(0xFFF08AD0), Color(0xFFF08AD0)),
    ANDROMEDA("Andromeda", "2.5 M ly", true, true,
        listOf(Color(0xFF283167), Color(0xFF19234F), Color(0xFF0A1845), Color(0xFF061242)), Color(0xFFFFC66E), Color(0xFFFFC66E)),
    EDGE_OF_LIGHT("Edge of light", "13.8 B ly", true, true,
        listOf(Color(0xFF0D1D46), Color(0xFF051333), Color(0xFF02102F), Color(0xFF000B29)), Color(0xFFFF9E6B), Color(0xFFFF9E6B));

    val page: androidx.compose.ui.graphics.Brush get() = androidx.compose.ui.graphics.Brush.verticalGradient(stops)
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
    /** The sky theme in use, or null for the normal light/dark look with an accent color. */
    var sky by mutableStateOf<Sky?>(null)
        private set
    /** The last color picked in the custom picker (kept even when a preset is selected). */
    var custom by mutableStateOf(Color(0xFF8B7CFF))
        private set
    /** Material You: colors taken from the phone's wallpaper (Android 12 and newer). */
    var dynamic by mutableStateOf(false)
        private set

    /** Wallpaper colors exist on Android 12 (API 31) and newer. */
    val dynamicAvailable: Boolean get() = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S

    fun shades(): Shades = if (accent == Accent.CUSTOM) shadesFor(custom) else Shades(accent.light, accent.dark)

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        mode = runCatching { ThemeMode.valueOf(p.getString("mode", null)!!) }.getOrDefault(ThemeMode.SYSTEM)
        accent = runCatching { Accent.valueOf(p.getString("accent", null)!!) }.getOrDefault(Accent.VIOLET)
        if (p.contains("custom")) custom = Color(p.getInt("custom", 0))
        sky = p.getString("sky", null)?.let { n -> Sky.entries.firstOrNull { it.name == n } }
        // people who never changed the look get their wallpaper colors; anyone who picked an accent keeps it
        dynamic = dynamicAvailable && p.getBoolean("dynamic", !p.contains("accent"))
    }

    /** Choose a sky theme (or null to go back to the normal look). */
    fun setSky(context: Context, value: Sky?) {
        sky = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("sky", value?.name ?: "").apply()
    }

    fun set(
        context: Context, mode: ThemeMode = this.mode, accent: Accent = this.accent, custom: Color = this.custom,
        dynamic: Boolean = this.dynamic,
    ) {
        this.mode = mode
        this.accent = accent
        this.custom = custom
        this.dynamic = dynamic && dynamicAvailable
        this.sky = null // choosing a mode or accent goes back to the normal look
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("mode", mode.name).putString("accent", accent.name).putInt("custom", custom.toArgb())
            .putString("sky", "").putBoolean("dynamic", this.dynamic)
            .apply()
    }

    /** The bright shade, for the widget (which always draws on black). Read outside of Compose. */
    fun storedDarkShade(context: Context): Color {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        Sky.entries.firstOrNull { it.name == p.getString("sky", null) }?.let { return it.widgetAccent }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
            p.getBoolean("dynamic", !p.contains("accent"))
        ) return Color(context.getColor(android.R.color.system_accent1_200))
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

/** A second, related accent (the hue turned a little), so cards and buttons aren't all one color. */
private fun tertiaryOf(p: Color, dark: Boolean): Color {
    val hsv = hsvOf(p)
    val h = (hsv[0] + 55f) % 360f
    return if (dark) Color.hsv(h, hsv[1].coerceIn(0.35f, 0.7f), hsv[2].coerceAtLeast(0.8f))
    else Color.hsv(h, hsv[1].coerceIn(0.45f, 0.85f), hsv[2].coerceIn(0.35f, 0.6f))
}

private fun lightScheme(p: Color, error: Color, bgOverride: Color? = null, ink: Color = Color(0xFF141416)): ColorScheme {
    val bg = bgOverride ?: Color(0xFFF4F4F7) // soft grey page; cards are white (see cardColor)
    val t = tertiaryOf(p, false)
    return lightColorScheme(
        tertiary = t, onTertiary = onColor(t),
        tertiaryContainer = lerp(bg, t, 0.18f), onTertiaryContainer = lerp(t, Black, 0.6f),
        primary = p, onPrimary = onColor(p),
        primaryContainer = lerp(bg, p, 0.13f), onPrimaryContainer = lerp(p, Black, 0.55f),
        secondaryContainer = lerp(bg, p, 0.28f), onSecondaryContainer = lerp(p, Black, 0.55f),
        background = bg, surface = bg, onBackground = ink, onSurface = ink,
        surfaceVariant = Color(0xFFECECF1), onSurfaceVariant = if (bgOverride != null) lerp(ink, Color.White, 0.25f) else Color(0xFF5D6068),
        surfaceContainerLowest = White, surfaceContainerLow = Color(0xFFFAFAFC), surfaceContainer = Color(0xFFF0F0F3),
        // dialogs and menus: a soft tint of the sky instead of near-white, so they match the page
        surfaceContainerHigh = if (bgOverride != null) lerp(lerp(bg, White, 0.45f), p, 0.07f) else Color(0xFFEEEEF1),
        surfaceContainerHighest = Color(0xFFE8E8EC),
        error = error, outline = Color(0xFFB9BAC0), outlineVariant = Color(0xFFE2E2E6),
    )
}

private fun darkScheme(p: Color, black: Boolean, error: Color, bgOverride: Color? = null): ColorScheme {
    val bg = bgOverride ?: if (black) Black else Color(0xFF121214)
    fun up(step: Float) = lerp(bg, White, step)
    val t = tertiaryOf(p, true)
    return darkColorScheme(
        tertiary = t, onTertiary = onColor(t),
        tertiaryContainer = lerp(bg, t, 0.28f), onTertiaryContainer = White,
        primary = p, onPrimary = onColor(p),
        primaryContainer = lerp(bg, p, if (black) 0.20f else 0.24f), onPrimaryContainer = White,
        secondaryContainer = lerp(bg, p, 0.35f), onSecondaryContainer = White,
        background = bg, surface = bg, onBackground = Color(0xFFEDEDF0), onSurface = Color(0xFFEDEDF0),
        surfaceVariant = up(0.07f),
        // on a sky the secondary text must stay readable on the lighter blues, so it is near-white there
        onSurfaceVariant = if (bgOverride != null) lerp(White, bg, 0.12f) else Color(0xFFA2A3AB),
        surfaceContainerLowest = bg, surfaceContainerLow = up(0.03f), surfaceContainer = up(0.05f),
        surfaceContainerHigh = up(0.08f), surfaceContainerHighest = up(0.11f),
        error = error, outline = up(0.30f), outlineVariant = up(0.12f),
    )
}

/** True when the chosen mode (or the phone, for System) is dark. */
@Composable
fun isDarkAppearance(): Boolean = Appearance.sky?.dark ?: when (Appearance.mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK, ThemeMode.BLACK -> true
}

@Composable
fun BudgetTheme(content: @Composable () -> Unit) {
    val dark = isDarkAppearance()
    val sky = Appearance.sky
    val shades = if (sky != null) Shades(sky.accent, sky.accent) else Appearance.shades()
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val wallpaper: ColorScheme? =
        if (sky == null && Appearance.dynamic && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            if (!dark) androidx.compose.material3.dynamicLightColorScheme(context)
            else androidx.compose.material3.dynamicDarkColorScheme(context).let { d ->
                if (Appearance.mode == ThemeMode.BLACK) d.copy(
                    background = Black, surface = Black, surfaceContainerLowest = Black,
                    surfaceContainerLow = lerp(Black, d.surfaceContainerLow, 0.6f),
                ) else d
            }
        } else null
    val scheme = when {
        wallpaper != null -> wallpaper.copy(error = error)
        sky != null && sky.dark -> darkScheme(primary, false, error, sky.stops.last())
        sky != null -> lightScheme(primary, error, sky.stops[1], Color(0xFF0F1B3D))
        !dark -> lightScheme(primary, error)
        else -> darkScheme(primary, Appearance.mode == ThemeMode.BLACK, error)
    }
    // plain Text outside a Scaffold/Surface (sheets, dialogs, popups) would otherwise default to black, unreadable on dark themes
    CompositionLocalProvider(LocalCaution provides caution, LocalContentColor provides scheme.onBackground) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
