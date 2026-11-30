package app.budgettracker.android.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Teal = Color(0xFF0B5D63)
val TealLight = Color(0xFF53B5AE)
val Warn = Color(0xFFC4361B)
val Amber = Color(0xFFC08A1E)
val WarnDark = Color(0xFFFF7A5C)

private val LightColors = lightColorScheme(
    primary = Teal, onPrimary = Color.White,
    primaryContainer = Color(0xFFD5E9EA), onPrimaryContainer = Color(0xFF07393D),
    secondaryContainer = Color(0xFFB9D5D6),
    background = Color.White, surface = Color.White,
    surfaceVariant = Color(0xFFEEF4F4), onSurfaceVariant = Color(0xFF5D656B),
    error = Warn, outlineVariant = Color(0xFFDDE2E3),
)

private val DarkColors = darkColorScheme(
    primary = TealLight, onPrimary = Color(0xFF00201F),
    primaryContainer = Color(0xFF0B5D63), onPrimaryContainer = Color.White,
    secondaryContainer = Color(0xFF24494A),
    background = Color(0xFF0D1416), surface = Color(0xFF0D1416),
    surfaceVariant = Color(0xFF132022), onSurfaceVariant = Color(0xFF93A0A3),
    error = WarnDark, outlineVariant = Color(0xFF24302F),
)

@Composable
fun BudgetTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}
