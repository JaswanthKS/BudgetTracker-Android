package app.budgettracker.android.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Shared pieces: connected button groups, tonal headline cards and the big page titles.

/** Room left at the bottom of every page, so the last card isn't pressed against the bar. */
val NavClearance = 28.dp

@Composable
fun BottomSpace() = Spacer(Modifier.height(NavClearance))

/** Big, bold page title. */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier, fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Connected button group: options side by side with small inner corners and fully round ends.
 * The chosen one becomes a full pill with a check mark.
 */
@Composable
fun ConnectedButtonGroup(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    fontSize: Int = 14,
) {
    val idle = MaterialTheme.colorScheme.surfaceContainerHigh
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            val bg by animateColorAsState(if (sel) MaterialTheme.colorScheme.primary else idle, label = "seg")
            val fg = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            val full = CornerSize(50)
            val small = CornerSize(8.dp)
            val shape = when {
                sel || options.size == 1 -> RoundedCornerShape(full)
                i == 0 -> RoundedCornerShape(full, small, small, full)
                i == options.lastIndex -> RoundedCornerShape(small, full, full, small)
                else -> RoundedCornerShape(small)
            }
            Row(
                Modifier.weight(1f).height(height).clip(shape).background(bg)
                    .selectable(selected = sel, role = Role.RadioButton, onClick = { onSelect(i) })
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (sel) {
                    PathIcon(Icons24.CHECK, fg, 16.dp, 2.6f)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    label, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold, color = fg,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Colors for text and graphics that sit on a [HeroCard]. */
class HeroColors(val content: Color, val soft: Color, val accent: Color, val track: Color)

/** What a [HeroCard] uses: a tonal orange fill. */
@Composable
fun heroColors(): HeroColors {
    val cs = MaterialTheme.colorScheme
    return HeroColors(cs.onPrimaryContainer, cs.onPrimaryContainer.copy(alpha = 0.78f), cs.primary, cs.onPrimaryContainer.copy(alpha = 0.16f))
}

/** The headline card of a page: big rounded corners and a tonal fill in the accent color. */
@Composable
fun HeroCard(modifier: Modifier = Modifier, padding: Dp = 22.dp, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.primaryContainer, contentColor = heroColors().content) {
        Column(Modifier.padding(padding), content = content)
    }
}

/** An icon on a quiet tile: the start of a settings row. */
@Composable
fun SettingIcon(path: String, tint: Color = MaterialTheme.colorScheme.onSurface, size: Dp = 42.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(35)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) { PathIcon(path, tint, size * 0.5f, 1.9f) }
}
