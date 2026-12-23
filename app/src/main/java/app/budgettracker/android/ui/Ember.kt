package app.budgettracker.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.budgettracker.android.data.EntryGroup
import app.budgettracker.android.data.Expense

// The Ember look: a bold top ("hero") that a sheet with round corners slides over. Orange in the light theme, black in the black one.

/** How many heroes are on screen, so the status bar icons know when to be white. */
object HeroBar {
    var shown by mutableIntStateOf(0)
}

private val SheetRound = 32.dp

/** The top of a page. It reaches behind the status bar; end the page with [SheetColumn] or [overHero]. */
@Composable
fun Hero(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val e = LocalEmber.current
    DisposableEffect(Unit) {
        HeroBar.shown++
        onDispose { HeroBar.shown-- }
    }
    CompositionLocalProvider(LocalContentColor provides e.heroInk) {
        // the extra room at the bottom is what the sheet's round corners sit on
        Column(modifier.fillMaxWidth().background(e.hero).statusBarsPadding().padding(bottom = SheetRound), content = content)
    }
}

/** Keeps the hero's color behind the status bar once the page has scrolled, so its white icons stay readable. */
@Composable
fun StatusStrip() = Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(LocalEmber.current.heroTop))

/** Pulls whatever follows a [Hero] up over its bottom edge. */
fun Modifier.overHero(): Modifier = layout { measurable, c ->
    val up = SheetRound.roundToPx()
    val taller = if (!c.hasBoundedHeight) c
        else c.copy(minHeight = if (c.hasFixedHeight) c.maxHeight + up else c.minHeight, maxHeight = c.maxHeight + up)
    val p = measurable.measure(taller)
    layout(p.width, (p.height - up).coerceAtLeast(0)) { p.place(0, -up) }
}

/** The page's sheet, over the bottom of the hero. */
@Composable
fun SheetColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Column(
            modifier.overHero().fillMaxWidth().clip(RoundedCornerShape(topStart = SheetRound, topEnd = SheetRound))
                .background(MaterialTheme.colorScheme.background),
            content = content,
        )
    }
}

/** A round icon button on the hero. [on] fills it, e.g. while a filter is active. */
@Composable
fun HeroButton(icon: String, label: String, on: Boolean = false, onClick: () -> Unit) {
    val e = LocalEmber.current
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(if (on) e.pill else e.heroChip).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { PathIcon(icon, if (on) e.pillInk else e.heroInk, 20.dp, 2f) }
}

/** Two or more views to switch between, on the hero. */
@Composable
fun HeroSegments(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val e = LocalEmber.current
    Row(modifier.fillMaxWidth().clip(CircleShape).background(e.heroChip).padding(4.dp)) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            Box(
                Modifier.weight(1f).height(44.dp).clip(CircleShape).then(if (sel) Modifier.background(e.pill) else Modifier)
                    .selectable(selected = sel, role = Role.Tab, onClick = { onSelect(i) }),
                contentAlignment = Alignment.Center,
            ) { Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (sel) e.pillInk else e.heroInk, maxLines = 1) }
        }
    }
}

/**
 * The month so far as a rising line: [totals] is what had been spent by the end of each day, out of [days] in the month.
 * The dotted line is the [budget], when there is one.
 */
@Composable
fun SpendCurve(totals: List<Double>, days: Int, budget: Double, modifier: Modifier = Modifier) {
    val e = LocalEmber.current
    Canvas(modifier.semantics { contentDescription = "Spending so far this month" }) {
        val last = totals.lastOrNull() ?: return@Canvas
        val peak = maxOf(budget, last)
        if (peak <= 0) return@Canvas
        val room = 10.dp.toPx()
        fun x(i: Int) = size.width * i / (days - 1).coerceAtLeast(1)
        fun y(v: Double) = room + (size.height - room) * (1f - (v / peak).toFloat())
        val line = Path().apply {
            moveTo(0f, y(totals[0]))
            for (i in 1 until totals.size) {
                val mid = (x(i - 1) + x(i)) / 2f
                cubicTo(mid, y(totals[i - 1]), mid, y(totals[i]), x(i), y(totals[i]))
            }
        }
        val end = Offset(x(totals.lastIndex), y(last))
        val fill = Path().apply { addPath(line); lineTo(end.x, size.height); lineTo(0f, size.height); close() }
        drawPath(fill, e.curve.copy(alpha = 0.14f))
        if (budget > 0) drawLine(
            e.heroInk.copy(alpha = 0.65f), Offset(0f, y(budget)), Offset(size.width, y(budget)), 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 6.dp.toPx())),
        )
        drawPath(line, e.curve, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        val r = 6.5.dp.toPx()
        drawCircle(e.curve, r, Offset(end.x.coerceIn(r, size.width - r), end.y))
    }
}

/** A filter that is on or off. */
@Composable
fun EmberChip(label: String, on: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.height(42.dp).clip(CircleShape).background(if (on) cs.primary else LocalEmber.current.soft)
            .selectable(selected = on, role = Role.Tab, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (on) cs.onPrimary else cs.onSurface, maxLines = 1) }
}

/** The one row that stands for a group: "Dryer ×2" and what they cost together. */
fun EntryGroup.asOne(): Expense =
    if (entries.size == 1) first else first.copy(name = "${first.name} ×${entries.size}", amount = total, receipts = emptyList())

/** A group as one row. Tapping a single entry opens it; tapping repeats shows each of them underneath. */
@Composable
fun GroupedRow(g: EntryGroup, meta: (Expense) -> String, onOpen: (Expense) -> Unit) {
    if (g.entries.size == 1) ExpenseRow(g.first, meta(g.first)) { onOpen(g.first) }
    else {
        var open by rememberSaveable(g.key) { mutableStateOf(false) }
        ExpenseRow(g.asOne(), meta(g.first)) { open = !open }
        if (open) g.entries.forEach { e -> ExpenseRow(e, meta(e), Modifier.padding(start = 24.dp)) { onOpen(e) } }
    }
}
