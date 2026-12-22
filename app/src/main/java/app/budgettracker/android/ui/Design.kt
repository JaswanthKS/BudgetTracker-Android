package app.budgettracker.android.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.Categories
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.money

/** Digits that line up in columns (every digit is the same width). */
val Tnum = TextStyle(fontFeatureSettings = "tnum")

/** The name shown in the greeting. Kept on this phone; falls back to the Google account's first name. */
object ProfilePrefs {
    var name by mutableStateOf("")
        private set

    fun load(context: Context) {
        name = context.getSharedPreferences("profile", Context.MODE_PRIVATE).getString("name", "") ?: ""
    }

    fun set(context: Context, value: String) {
        name = value.trim().take(30)
        context.getSharedPreferences("profile", Context.MODE_PRIVATE).edit().putString("name", name).apply()
    }
}

/** A small stroke icon drawn from 24x24 SVG path data. */
@Composable
fun PathIcon(path: String, tint: Color, size: Dp = 22.dp, strokeWidth: Float = 1.8f) {
    val p = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(Modifier.size(size)) {
        val s = this.size.width / 24f
        scale(s, s, pivot = Offset.Zero) {
            drawPath(p, tint, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

object Icons24 {
    const val HOME = "M4 11l8-7 8 7v9H4z M10 20v-6h4v6"
    const val LIST = "M5 6h14 M5 12h14 M5 18h14"
    const val BARS = "M6 20V11 M12 20V5 M18 20v-6"
    const val SLIDERS = "M4 7h10 M18 7h2 M4 17h2 M10 17h10 M16 5v4 M8 15v4"
    const val PLUS = "M12 5v14 M5 12h14"
    const val CHEVRON = "M9 6l6 6-6 6"
    const val CALENDAR = "M5 6h14v14H5z M5 10h14 M9 3v4 M15 3v4"
    const val SEARCH = "M11 4a7 7 0 1 0 0 14a7 7 0 0 0 0-14z M20 20l-4-4"
    const val CHECK = "M5 12l5 5L20 7"
    const val BELL = "M6 9a6 6 0 0 1 12 0c0 6 2.5 8 2.5 8h-17S6 15 6 9z M10.5 20.5a1.7 1.7 0 0 0 3 0"
    const val RECEIPT = "M6 3h12v18l-3-2-3 2-3-2-3 2V3z M9 8h6 M9 12h6"
    const val TARGET = "M12 21a9 9 0 1 0 0-18a9 9 0 0 0 0 18z M12 16a4 4 0 1 0 0-8a4 4 0 0 0 0 8z M12 12h.01"
    const val WEEK = "M5 6h14v14H5z M5 10h14 M9 3v4 M15 3v4 M8.5 14h7"
    const val LOCK = "M6 11h12v9H6z M8.5 11V8a3.5 3.5 0 0 1 7 0v3"
    const val WALLET = "M4 7a2 2 0 0 1 2-2h12v3 M4 7v11a2 2 0 0 0 2 2h14V9H6a2 2 0 0 1-2-2z M16.5 14.5h.01"
    const val CARD = "M3 6h18v12H3z M3 10h18 M7 14.5h3"
    const val TAG = "M4 12V5a1 1 0 0 1 1-1h7l8 8-8 8z M8 8h.01"
    const val GLOBE = "M12 21a9 9 0 1 0 0-18a9 9 0 0 0 0 18z M3 12h18 M12 3a14 14 0 0 1 0 18 M12 3a14 14 0 0 0 0 18"
    const val SWAP = "M7 4L3 8l4 4 M3 8h14 M17 20l4-4-4-4 M21 16H7"
    const val PALETTE = "M12 21a9 9 0 1 1 9-9c0 2.5-2 3.6-3.6 3.6h-1.8a1.8 1.8 0 0 0-1.3 3A1.6 1.6 0 0 1 12 21z M7.5 11h.01 M12 7.5h.01 M16.5 11h.01"
    const val DOWNLOAD = "M12 4v11 M7.5 10.5L12 15l4.5-4.5 M5 20h14"
    const val HELP = "M12 21a9 9 0 1 0 0-18a9 9 0 0 0 0 18z M9.6 9.4a2.5 2.5 0 0 1 4.8.9c0 1.7-2.4 2.2-2.4 3.7 M12 17h.01"
    const val MIC = "M12 3.5a3 3 0 0 0-3 3v5a3 3 0 0 0 6 0v-5a3 3 0 0 0-3-3z M5.5 11a6.5 6.5 0 0 0 13 0 M12 17.5V21"
    const val REPEAT = "M17 3l3.5 3.5L17 10 M20.5 6.5H7a4 4 0 0 0-4 4v.5 M7 21l-3.5-3.5L7 14 M3.5 17.5H17a4 4 0 0 0 4-4V13"
    const val LOGOUT = "M9 20H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1h4 M15.5 16.5L20 12l-4.5-4.5 M20 12H9"
}

private class CatStyle(val path: String, val color: Color)

private val styles = mapOf(
    "Food & drinks" to CatStyle("M5 8h11v6a4 4 0 0 1-4 4H9a4 4 0 0 1-4-4V8z M16 10h2a2 2 0 0 1 0 4h-2 M8 3v2 M12 3v2", Color(0xFFE08A2B)),
    "Transport" to CatStyle("M5 16v-4l2-5h10l2 5v4 M5 12h14 M7 16v2 M17 16v2", Color(0xFF3D7BE0)),
    "Groceries" to CatStyle("M3 4h2l2.4 10h9.2L19 7H6.2 M9 19.5h.01 M16 19.5h.01", Color(0xFF2FA05E)),
    "Laundry" to CatStyle("M12 3s6 6.2 6 10.5a6 6 0 0 1-12 0C6 9.2 12 3 12 3z", Color(0xFF17A2B8)),
    "Bills & rent" to CatStyle("M6 3h12v18l-3-2-3 2-3-2-3 2V3z M9 8h6 M9 12h6", Color(0xFF8B5CD6)),
    "Entertainment" to CatStyle("M4 6h16v12H4z M10 9.5l5 2.5-5 2.5z", Color(0xFFD6457A)),
    "Shopping" to CatStyle("M6 8h12l-1 12H7L6 8z M9 8a3 3 0 0 1 6 0", Color(0xFFC79A12)),
    "Health & fitness" to CatStyle("M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z", Color(0xFFE0524D)),
    "Personal care" to CatStyle("M12 4l1.8 4.7L18.5 10.5l-4.7 1.8L12 17l-1.8-4.7L5.5 10.5l4.7-1.8z", Color(0xFFC455C4)),
    "Travel" to CatStyle("M3 13l18-8-6 16-3-7-9-1z", Color(0xFF1E9AA8)),
    "Education" to CatStyle("M5 4h10a3 3 0 0 1 3 3v13H8a3 3 0 0 1-3-3V4z M8 17h10", Color(0xFF5B6CE0)),
    "Gifts & giving" to CatStyle("M4 10h16v10H4z M3 7h18v3H3z M12 7v13 M12 7c-2-4-5-3-4 0 M12 7c2-4 5-3 4 0", Color(0xFFE0735A)),
)
private val otherStyle = CatStyle("M6 12h.01 M12 12h.01 M18 12h.01", Color(0xFF7A8088))
private const val TAG_ICON = "M4 12V5a1 1 0 0 1 1-1h7l8 8-8 8z M8 8h.01"

private fun styleOf(category: String): CatStyle =
    styles[category]
        ?: Categories.custom.firstOrNull { it.name == category }?.let { CatStyle(TAG_ICON, Color(it.color.toInt())) }
        ?: otherStyle

fun catColor(category: String): Color = styleOf(category).color

/** A rounded colored square with the category's icon. */
@Composable
fun CategoryTile(category: String, size: Dp = 42.dp) {
    val st = styleOf(category)
    val onSky = Appearance.sky != null
    // on a sky the tile is a light chip with the category color as the icon, so it reads on any blue
    val ink = if (onSky) lerp(st.color, Color.Black, 0.15f)
        else if (isDarkAppearance()) lerp(st.color, Color.White, 0.25f) else lerp(st.color, Color.Black, 0.2f)
    // Material 3 Expressive: every category gets its own shape (scalloped, clover, sunny, rounded square, circle)
    Box(
        Modifier.size(size).clip(shapeFor(category))
            .background(if (onSky) Color.White.copy(alpha = 0.9f) else st.color.copy(alpha = if (isDarkAppearance()) 0.24f else 0.18f)),
        contentAlignment = Alignment.Center,
    ) { PathIcon(st.path, ink, size * 0.52f) }
}

/** White cards on a soft grey page in light mode; slightly raised cards in dark mode. */
@Composable
fun cardColor(): Color {
    // on a sky theme cards are frosted glass over the gradient
    Appearance.sky?.let { return Color.White.copy(alpha = if (it.dark) 0.14f else 0.60f) }
    return if (isDarkAppearance()) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLowest
}

/** Like [cardColor] but solid, for sheets and anything that sits over other content. */
@Composable
fun sheetColor(): Color {
    val sky = Appearance.sky ?: return cardColor()
    return if (sky.dark) lerp(sky.stops.last(), Color.White, 0.10f) else Color.White
}

/** The page behind every screen: the sky's gradient, plus faint stars on the night skies. */
@Composable
fun SkyBackdrop(sky: Sky, modifier: Modifier = Modifier) {
    Box(
        modifier.drawWithCache {
            val brush = sky.page
            val stars = if (!sky.stars) emptyList() else {
                val rnd = java.util.Random(7L)
                List(48) {
                    val x = rnd.nextFloat() * size.width
                    val y = rnd.nextFloat() * size.height
                    val r = (0.6f + rnd.nextFloat() * 1.4f) * density
                    Triple(Offset(x, y), r, 0.25f + rnd.nextFloat() * 0.55f)
                }
            }
            onDrawBehind {
                drawRect(brush)
                stars.forEach { (c, r, a) -> drawCircle(Color.White.copy(alpha = a), r, c) }
            }
        },
    )
}

@Composable
fun AppCard(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = cardColor()) {
        Column(Modifier.padding(padding), content = content)
    }
}

/** Big, quiet heading for a block of the page. */
@Composable
fun BlockTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, fontSize = 18.sp, fontWeight = FontWeight.Bold)
}

/**
 * Corner shape for row [i] of [n] in a segmented list: big rounded ends, small corners between rows
 * (the rows sit 3 dp apart, Material 3 Expressive style).
 */
fun groupShape(i: Int, n: Int): RoundedCornerShape {
    val top = if (i == 0) 24.dp else 6.dp
    val bottom = if (i == n - 1) 24.dp else 6.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** Space between rows of a segmented list. */
val SegmentGap = 3.dp

/** A small tappable box that opens a menu: label on top, current choice below. */
@Composable
fun FilterDropdown(label: String, options: List<String>, selected: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(50)).background(cardColor())
                .clickable { open = true }.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // the label is only a hint now: the current choice speaks for itself
            Text(options[selected], Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("▾", Modifier.padding(start = 6.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onPick(i) }) }
        }
    }
}

/** The extra bits at the end of an entry's detail line: "· #goa-trip · split". */
fun extrasText(e: Expense): String =
    (if (e.tags.isNotEmpty()) " · " + e.tags.joinToString(" ") { "#$it" } else "") + (if (e.split.isNotEmpty()) " · split" else "")

/** One expense: category tile, name, a line of detail, and the amount. */
@Composable
fun ExpenseRow(e: Expense, meta: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CategoryTile(e.category)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.name, Modifier.weight(1f, fill = false), fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // a small receipt mark when one is attached
                if (e.receipts.isNotEmpty()) Box(Modifier.padding(start = 6.dp)) {
                    PathIcon(Icons24.RECEIPT, MaterialTheme.colorScheme.onSurfaceVariant, 14.dp, 2f)
                }
            }
            Text(meta, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(money(e.amount), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = Tnum)
    }
}

/** A light tap on the phone's vibration motor, e.g. when an entry is added. */
@Composable
fun rememberTick(): () -> Unit {
    val h = LocalHapticFeedback.current
    return { h.performHapticFeedback(HapticFeedbackType.LongPress) }
}

/** Edit / delete dialog for one entry, wired to the view model. Shows nothing while [editing] is null. */
@Composable
fun EditEntryHost(vm: BudgetViewModel, notify: Notify, editing: Expense?, onClose: () -> Unit) {
    val e = editing ?: return
    // one per entry being edited; uploads that the entry doesn't keep are cleaned up when it closes
    val receipts = rememberReceiptEditor(vm, e.receipts, e.id)
    val local by vm.local.collectAsStateWithLifecycle()
    // the entry with any unsaved changes, once Split was tapped
    var splitting by remember(e.id) { mutableStateOf<Expense?>(null) }
    // the same changes, kept for the form in case the split is cancelled
    var kept by remember(e.id) { mutableStateOf(e) }
    val draft = splitting
    if (draft != null) {
        SplitDialog(draft, onDismiss = { splitting = null }) { parts ->
            val made = vm.split(e, draft, parts)
            notify("Split into ${made.size}") { vm.unsplit(made, e) }
            onClose()
        }
        return
    }
    EditExpenseDialog(
        expense = e,
        receipts = if (local) null else receipts,
        recentTags = recentTags(vm),
        onSplit = { kept = it; splitting = it },
        start = kept,
        onAddPayMethod = vm::addPayMethod,
        onDismiss = onClose,
        onSave = { updated, catChanged ->
            vm.update(e, updated)
            if (catChanged) {
                val n = vm.learn(updated.name, updated.category)
                notify("${updated.name} is now always ${updated.category}" + if (n > 0) " · fixed $n past" else "", null)
            } else notify(
                when {
                    updated.unaccounted && !e.unaccounted -> "Marked unaccounted · not in your budget"
                    !updated.unaccounted && e.unaccounted -> "Counted in your budget again"
                    else -> "Saved"
                },
            ) { vm.update(updated, e) }
            onClose()
        },
        onDelete = {
            vm.remove(listOf(e))
            notify("Deleted ${e.name}") { vm.restore(listOf(e)) }
            onClose()
        },
    )
}

/** The Google account photo in a circle, or the first letter of the name while it loads (or if there is none). */
@Composable
fun Avatar(photoUrl: String?, letter: Char, size: Dp = 48.dp) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, photoUrl) {
        value = if (photoUrl.isNullOrBlank() || !photoUrl.startsWith("https://")) null else withContext(Dispatchers.IO) {
            runCatching {
                java.net.URL(photoUrl).openStream().use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        }
    }
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) Image(b, contentDescription = "Profile photo", Modifier.size(size), contentScale = ContentScale.Crop)
        else Text(letter.uppercase(), fontSize = (size.value * 0.38f).sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimary)
    }
}

/** Friendly placeholder for a screen or list with nothing to show. */
@Composable
fun EmptyState(iconPath: String, title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            PathIcon(iconPath, MaterialTheme.colorScheme.primary, 30.dp, 1.8f)
        }
        Gap(12)
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(body, Modifier.padding(top = 4.dp), fontSize = 14.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

class StackBar(val label: String, val parts: List<Pair<Color, Double>>, val highlighted: Boolean)

/** One bar per period, each split into colored slices by category. */
@Composable
fun StackedBars(bars: List<StackBar>, modifier: Modifier = Modifier) {
    val peak = (bars.maxOfOrNull { b -> b.parts.sumOf { it.second } } ?: 0.0).coerceAtLeast(0.01)
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val n = bars.size.coerceAtLeast(1)
            val gap = 6.dp.toPx()
            val bw = (size.width - gap * (n - 1)) / n
            bars.forEachIndexed { i, b ->
                var y = size.height
                val x = i * (bw + gap)
                b.parts.forEach { (c, v) ->
                    val h = (v / peak * size.height).toFloat()
                    if (h > 0f) {
                        drawRect(c.copy(alpha = if (b.highlighted) 1f else 0.5f), Offset(x, y - h), Size(bw, h))
                        y -= h
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            bars.forEachIndexed { i, b ->
                val show = b.highlighted || bars.size <= 7 || (bars.size - 1 - i) % 2 == 0
                Text(
                    if (show) b.label else "", Modifier.weight(1f), fontSize = 11.sp, textAlign = TextAlign.Center,
                    maxLines = 1, softWrap = false,
                    fontWeight = if (b.highlighted) FontWeight.Bold else FontWeight.Normal,
                    color = if (b.highlighted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A ring split into category slices, with [content] in the middle. */
@Composable
fun Donut(parts: List<Pair<Color, Double>>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val total = parts.sumOf { it.second }
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val w = 20.dp.toPx()
            val inset = w / 2
            val sz = Size(size.width - w, size.height - w)
            if (total <= 0) drawArc(track, 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(w))
            else {
                var start = -90f
                parts.forEach { (c, v) ->
                    val sweep = (v / total * 360f).toFloat()
                    drawArc(c, start, (sweep - 1.5f).coerceAtLeast(0.5f), false, Offset(inset, inset), sz, style = Stroke(w))
                    start += sweep
                }
            }
        }
        content()
    }
}
