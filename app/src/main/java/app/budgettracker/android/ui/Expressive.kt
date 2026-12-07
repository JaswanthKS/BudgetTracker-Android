package app.budgettracker.android.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Material 3 Expressive pieces: playful shapes, a wavy progress line, connected button groups,
// tonal headline cards and the big page titles.

/** Room left at the bottom of every page so the last card can scroll clear of the floating bar. */
val NavClearance = 116.dp

@Composable
fun BottomSpace() = Spacer(Modifier.height(NavClearance))

/** Big, bold page title. */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/**
 * A round shape whose edge rises and falls [lobes] times: few deep lobes make a clover,
 * many shallow ones a scalloped "cookie" or a sunny badge.
 */
private fun wavyCircle(lobes: Int, depth: Float, turn: Float = 0f): Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = min(cx, cy)
    val base = r * (1f - depth)
    val steps = 96
    for (i in 0..steps) {
        val t = (2 * PI * i / steps).toFloat()
        val rr = base + r * depth * cos(lobes * (t + turn))
        val x = cx + rr * cos(t)
        val y = cy + rr * sin(t)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

val CookieShape: Shape = wavyCircle(9, 0.07f)
val CloverShape: Shape = wavyCircle(4, 0.14f, (PI / 4).toFloat())
val SunnyShape: Shape = wavyCircle(12, 0.05f)
val SquircleShape: Shape = RoundedCornerShape(34)

private val categoryShapes = mapOf(
    "Food & drinks" to CloverShape,
    "Transport" to SunnyShape,
    "Groceries" to CookieShape,
    "Laundry" to CircleShape,
    "Bills & rent" to SquircleShape,
    "Entertainment" to CookieShape,
    "Shopping" to CloverShape,
    "Health & fitness" to CircleShape,
    "Personal care" to SunnyShape,
    "Travel" to CookieShape,
    "Education" to SquircleShape,
    "Gifts & giving" to CloverShape,
)
private val anyShapes = listOf(CookieShape, CloverShape, SunnyShape, SquircleShape, CircleShape)

/** The same category always gets the same shape. */
fun shapeFor(category: String): Shape = categoryShapes[category] ?: anyShapes[abs(category.hashCode()) % anyShapes.size]

/**
 * Material 3 Expressive progress: a gently moving wave up to [fraction], then a flat track and a stop dot.
 */
@Composable
fun WavyProgress(
    fraction: Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 16.dp,
    stroke: Dp = 5.dp,
    amplitude: Dp = 3.dp,
    wavelength: Dp = 20.dp,
) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(700), label = "wavy")
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    Canvas(modifier.fillMaxWidth().height(height)) {
        val sw = stroke.toPx()
        val amp = amplitude.toPx()
        val wl = wavelength.toPx()
        val mid = size.height / 2f
        val start = sw / 2f
        val endAll = size.width - sw / 2f
        val end = start + (endAll - start) * f
        val gap = if (f in 0.001f..0.999f) sw * 1.6f else 0f
        // the flat, empty part of the track and its stop dot
        if (end + gap < endAll) {
            drawLine(trackColor, Offset(end + gap, mid), Offset(endAll, mid), sw, StrokeCap.Round)
        }
        drawCircle(color, sw * 0.42f, Offset(endAll, mid))
        // the filled, wavy part (flattens near the start so the cap stays round)
        if (end > start) {
            val path = Path()
            var x = start
            path.moveTo(x, mid)
            val shift = phase * wl
            while (x <= end) {
                val ease = ((x - start) / (wl / 2f)).coerceIn(0f, 1f)
                path.lineTo(x, mid + amp * ease * sin(((x + shift) / wl) * 2f * PI.toFloat()))
                x += 1.5f
            }
            drawPath(path, color, style = Stroke(width = sw, cap = StrokeCap.Round))
        }
    }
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
    val idle = if (Appearance.sky != null) cardColor() else MaterialTheme.colorScheme.surfaceContainerHigh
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

/** What a [HeroCard] uses: a tonal accent fill, or frosted glass on a sky theme. */
@Composable
fun heroColors(): HeroColors {
    val cs = MaterialTheme.colorScheme
    return if (Appearance.sky != null) {
        HeroColors(cs.onSurface, cs.onSurfaceVariant, cs.primary, cs.onSurface.copy(alpha = 0.18f))
    } else {
        HeroColors(cs.onPrimaryContainer, cs.onPrimaryContainer.copy(alpha = 0.78f), cs.primary, cs.onPrimaryContainer.copy(alpha = 0.16f))
    }
}

/** The headline card of a page: big rounded corners and a tonal fill in the accent color. */
@Composable
fun HeroCard(modifier: Modifier = Modifier, padding: Dp = 22.dp, content: @Composable ColumnScope.() -> Unit) {
    val fill = if (Appearance.sky != null) cardColor() else MaterialTheme.colorScheme.primaryContainer
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp), color = fill, contentColor = heroColors().content) {
        Column(Modifier.padding(padding), content = content)
    }
}

/** An icon on a soft, tinted shape: the start of a settings row. */
@Composable
fun SettingIcon(path: String, tint: Color, shape: Shape = SquircleShape, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(shape).background(tint.copy(alpha = if (isDarkAppearance()) 0.24f else 0.16f)),
        contentAlignment = Alignment.Center,
    ) { PathIcon(path, tint, size * 0.52f, 2f) }
}
