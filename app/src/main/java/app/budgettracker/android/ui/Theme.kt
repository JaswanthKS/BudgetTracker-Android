package app.budgettracker.android.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.budgettracker.android.R

/** The two looks: an orange top on white, or true black, which saves battery on OLED screens. */
enum class ThemeMode(val label: String) { LIGHT("Light"), BLACK("Black") }

/**
 * Versions before 1.2.0 had more modes, accents, wallpaper colors and skies. Light stays Light, and Dark and Black
 * become Black. Everyone else (System, or a sky) gets null: follow the phone until a theme is picked.
 */
fun themeFromOldSettings(mode: String?, sky: String?): ThemeMode? = when {
    !sky.isNullOrBlank() -> null
    mode == "LIGHT" -> ThemeMode.LIGHT
    mode == "DARK" || mode == "BLACK" -> ThemeMode.BLACK
    else -> null
}

/** The theme chosen on this phone (You → Theme), kept on the device. */
object Appearance {
    private const val PREFS = "appearance"

    /** null until someone picks: the app then matches the phone's own light or dark setting. */
    var picked by mutableStateOf<ThemeMode?>(null)
        private set

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = p.getString("theme", null)
        picked = if (saved != null) ThemeMode.entries.firstOrNull { it.name == saved }
            else themeFromOldSettings(p.getString("mode", null), p.getString("sky", null))
    }

    fun set(context: Context, mode: ThemeMode) {
        picked = mode
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("theme", mode.name).apply()
    }
}

/** True when the black theme is showing. */
@Composable
fun isDarkAppearance(): Boolean = when (Appearance.picked) {
    ThemeMode.LIGHT -> false
    ThemeMode.BLACK -> true
    null -> isSystemInDarkTheme()
}

/** The bright orange used on black, also by the home-screen widget. */
val EmberOnBlack = Color(0xFFFF6A2B)

/** Text and icons on [EmberOnBlack]. */
val EmberInk = Color(0xFF140500)

/** Colors the Material scheme has no slot for. */
class EmberColors(
    /** the top of Home, Entries and You */
    val hero: Brush,
    /** its color at the very top, behind the status bar */
    val heroTop: Color,
    val heroInk: Color, val heroChip: Color,
    /** a filled label or the chosen segment on the hero */
    val pill: Color, val pillInk: Color,
    val curve: Color,
    /** cards and quiet buttons */
    val soft: Color,
    /** the empty part of a bar */
    val track: Color,
    /** within a limit, or spending less */
    val good: Color,
    /** close to a limit */
    val caution: Color,
    /** over budget or over a limit */
    val over: Color,
    /** the + button */
    val add: Color, val addInk: Color,
    /** bills in charts: neutral, so rent doesn't drown out everything else */
    val bills: Color,
)

/** Text fields and menus use the smallest shape; Material's own is nearly square. */
private val EmberShapes = androidx.compose.material3.Shapes(extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(16.dp))

private val LightEmber = EmberColors(
    hero = Brush.verticalGradient(listOf(Color(0xFFD8430F), Color(0xFFB42A05))), heroTop = Color(0xFFD8430F),
    heroInk = Color.White, heroChip = Color(0x473C0A00), pill = Color.White, pillInk = Color(0xFFA82805), curve = Color.White,
    soft = Color(0xFFF7F3F0), track = Color(0xFFE6DFDA), good = Color(0xFF0F7A4F), caution = Color(0xFF8A5A00), over = Color(0xFFB83408),
    add = Color(0xFF1C1614), addInk = Color.White, bills = Color(0xFF2B211D),
)

private val BlackEmber = EmberColors(
    hero = SolidColor(Color.Black), heroTop = Color.Black,
    heroInk = Color.White, heroChip = Color(0xFF1A1A1A), pill = EmberOnBlack, pillInk = EmberInk, curve = EmberOnBlack,
    soft = Color(0xFF141414), track = Color(0xFF2B2B2B), good = Color(0xFF5FD3A0), caution = Color(0xFFFFC94D), over = Color(0xFFFF8552),
    add = EmberOnBlack, addInk = EmberInk, bills = Color(0xFF8F8782),
)

val LocalEmber = staticCompositionLocalOf { LightEmber }

private val LightColors = lightColorScheme(
    primary = Color(0xFFC93A08), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE7DC), onPrimaryContainer = Color(0xFF7A2204),
    secondary = Color(0xFF6B6460), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE7DC), onSecondaryContainer = Color(0xFF7A2204),
    tertiary = Color(0xFF0B6E60), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD9F5F0), onTertiaryContainer = Color(0xFF064239),
    background = Color.White, onBackground = Color(0xFF1C1614), surface = Color.White, onSurface = Color(0xFF1C1614),
    surfaceVariant = Color(0xFFEDE7E3), onSurfaceVariant = Color(0xFF6B6460), surfaceTint = Color(0xFFC93A08),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFBF8F6), surfaceContainer = Color(0xFFF7F3F0),
    surfaceContainerHigh = Color(0xFFF7F3F0), surfaceContainerHighest = Color(0xFFEFE9E5),
    outline = Color(0xFF9A918C), outlineVariant = Color(0xFFEAE4E0),
    error = Color(0xFFB3261E), onError = Color.White,
)

private val BlackColors = darkColorScheme(
    primary = EmberOnBlack, onPrimary = EmberInk,
    primaryContainer = Color(0xFF33160A), onPrimaryContainer = Color(0xFFFFDBCB),
    secondary = Color(0xFFA8A4A1), onSecondary = Color.Black,
    secondaryContainer = Color(0xFF33160A), onSecondaryContainer = Color(0xFFFFDBCB),
    tertiary = Color(0xFF5CD6C4), onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF082B27), onTertiaryContainer = Color(0xFFC8F5EC),
    background = Color.Black, onBackground = Color.White, surface = Color.Black, onSurface = Color.White,
    surfaceVariant = Color(0xFF2B2B2B), onSurfaceVariant = Color(0xFFA8A4A1), surfaceTint = EmberOnBlack,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0E0E0E), surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1A1A1A), surfaceContainerHighest = Color(0xFF242424),
    outline = Color(0xFF6E6A67), outlineVariant = Color(0xFF232323),
    error = Color(0xFFFF8A80), onError = Color(0xFF370001),
)

/** Figtree (SIL Open Font License, see licenses/Figtree-OFL.txt). Symbols it lacks, such as ₹, use the phone's font. */
val Figtree = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

private val EmberType = Typography().run {
    Typography(
        displayLarge.copy(fontFamily = Figtree), displayMedium.copy(fontFamily = Figtree), displaySmall.copy(fontFamily = Figtree),
        headlineLarge.copy(fontFamily = Figtree), headlineMedium.copy(fontFamily = Figtree),
        // dialog titles
        headlineSmall.copy(fontFamily = Figtree, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        titleLarge.copy(fontFamily = Figtree), titleMedium.copy(fontFamily = Figtree, letterSpacing = 0.sp), titleSmall.copy(fontFamily = Figtree, letterSpacing = 0.sp),
        // Figtree is already open enough; Material's extra tracking makes small text look loose
        bodyLarge.copy(fontFamily = Figtree, letterSpacing = 0.sp), bodyMedium.copy(fontFamily = Figtree, letterSpacing = 0.sp), bodySmall.copy(fontFamily = Figtree, letterSpacing = 0.sp),
        labelLarge.copy(fontFamily = Figtree, letterSpacing = 0.sp), labelMedium.copy(fontFamily = Figtree, letterSpacing = 0.sp), labelSmall.copy(fontFamily = Figtree, letterSpacing = 0.sp),
    )
}

@Composable
fun BudgetTheme(content: @Composable () -> Unit) {
    val dark = isDarkAppearance()
    val scheme = if (dark) BlackColors else LightColors
    MaterialTheme(colorScheme = scheme, typography = EmberType, shapes = EmberShapes) {
        // plain Text outside a Scaffold/Surface (sheets, dialogs, popups) would otherwise default to black, unreadable on black
        CompositionLocalProvider(
            LocalEmber provides if (dark) BlackEmber else LightEmber,
            LocalContentColor provides scheme.onBackground,
            content = content,
        )
    }
}
