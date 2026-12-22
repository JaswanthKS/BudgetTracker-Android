package app.budgettracker.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.app.Activity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import app.budgettracker.android.data.Auth
import kotlinx.coroutines.launch
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.Figure
import app.budgettracker.android.data.Goal
import app.budgettracker.android.data.MonthStart
import app.budgettracker.android.data.Period
import app.budgettracker.android.data.budgetMonthOf
import app.budgettracker.android.data.monthSpan
import app.budgettracker.android.data.budgetStatus
import app.budgettracker.android.data.carryIn
import app.budgettracker.android.data.effectiveBudget
import app.budgettracker.android.data.headlineFigures
import app.budgettracker.android.data.inRange
import app.budgettracker.android.data.limitStatuses
import app.budgettracker.android.data.noSpendStreak
import app.budgettracker.android.data.money
import app.budgettracker.android.data.moneyShort
import app.budgettracker.android.data.sumRange
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun greeting(): String {
    val h = LocalTime.now().hour
    return when { h < 5 -> "Good evening"; h < 12 -> "Good morning"; h < 18 -> "Good afternoon"; else -> "Good evening" }
}

/** "▲ 12%" / "▼ 8%" against the same stretch of the previous period, or null when there is nothing to compare. */
private fun deltaText(f: Figure): Pair<String, Boolean>? {
    if (f.previous < 0.005) return null
    val pct = ((f.value - f.previous) / f.previous * 100).roundToInt()
    return when {
        pct == 0 -> "same" to false
        pct > 0 -> "▲ $pct%" to true
        else -> "▼ ${-pct}%" to false
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(vm: BudgetViewModel, notify: Notify, onSeeAll: () -> Unit, onOpenProfile: () -> Unit = {}, onEditButtons: () -> Unit = {}, onOpenBills: () -> Unit = {}) {
    val items by vm.items.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val syncError by vm.syncError.collectAsStateWithLifecycle()
    val income by vm.income.collectAsStateWithLifecycle()
    val unaccounted by vm.unaccounted.collectAsStateWithLifecycle()
    val user by vm.user.collectAsStateWithLifecycle()
    val local by vm.local.collectAsStateWithLifecycle()
    var showIncomeDialog by remember { mutableStateOf(false) }
    // remembered on this phone, so it stays as the person left it
    val unPrefs = LocalContext.current.applicationContext.getSharedPreferences("home", android.content.Context.MODE_PRIVATE)
    var unMonthsBack by remember { mutableStateOf(0) }
    var showUnaccounted by remember { mutableStateOf(unPrefs.getBoolean("showUnaccounted", false)) }
    var showProfile by remember { mutableStateOf(false) }
    var showRewind by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var goalToFund by remember { mutableStateOf<Goal?>(null) }
    var editing by remember { mutableStateOf<Expense?>(null) }
    val today = rememberToday()
    val tick = rememberTick()
    val figs = remember(items, today, MonthStart.day) { headlineFigures(items, today) }
    val month = figs[2]
    val streak = remember(items, today, MonthStart.day) { noSpendStreak(items, today) }
    // this month's budget: the usual one (or one set just for this month) plus anything carried over
    val span = monthSpan(today)
    val thisMonth = budgetMonthOf(today)
    val budgetNow = remember(items, settings, today) { effectiveBudget(settings, items, thisMonth) }
    val carried = remember(items, settings, today) { if (budgetNow > 0) carryIn(settings, items, thisMonth) else 0.0 }
    val b = remember(items, budgetNow, settings.recurring, today) { budgetStatus(items, budgetNow, today, settings.recurring) }
    val name = ProfilePrefs.name.ifBlank { user?.displayName?.substringBefore(' ').orEmpty() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Gap(20)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(greeting() + if (name.isNotBlank()) ", $name" else "", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PageTitle(today.month.getDisplayName(TextStyle.FULL, Locale.US))
            }
            // search lives on the Entries page
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(cardColor()).clickable(onClick = onSeeAll),
                contentAlignment = Alignment.Center,
            ) { PathIcon(Icons24.SEARCH, MaterialTheme.colorScheme.onSurfaceVariant, 20.dp, 2f) }
            Box(Modifier.padding(start = 10.dp).clip(CircleShape).clickable { showProfile = true }) {
                Avatar(user?.photoUrl?.toString(), name.firstOrNull() ?: user?.email?.firstOrNull() ?: '?', 40.dp)
            }
        }
        syncError?.let { Text(if (local) it else "Sync problem: $it", color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
        Gap(16)

        // ---------- hero: this month (Material 3 Expressive: tonal card, wavy progress) ----------
        val hc = heroColors()
        HeroCard {
            Text("Spent this month" + if (MonthStart.day > 1) " · ${Period.MONTH.longLabel(span.start)}" else "", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = hc.soft)
            Text(
                moneyShort(month.value), fontSize = 46.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp,
                color = hc.content, style = Tnum, maxLines = 1,
            )
            if (b != null) {
                val pct = (b.spent / b.budget * 100).roundToInt()
                Text("of ${moneyShort(b.budget)} budget · $pct%", fontSize = 14.sp, color = hc.soft)
                Gap(14)
                WavyProgress(
                    (b.spent / b.budget).toFloat(),
                    color = if (b.left < 0) MaterialTheme.colorScheme.error else hc.accent,
                    trackColor = hc.track,
                )
                Gap(14)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (b.left >= 0) "${moneyShort(b.left)} left · ${b.daysLeft} day${if (b.daysLeft != 1) "s" else ""}"
                        else "${moneyShort(-b.left)} over budget",
                        Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        color = if (b.left < 0) MaterialTheme.colorScheme.error else hc.content, style = Tnum,
                    )
                    if (b.left >= 0 && b.daysLeft > 0) {
                        Box(Modifier.clip(RoundedCornerShape(50)).background(hc.content.copy(alpha = 0.10f)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text("≈ ${moneyShort(b.perDay)} / day", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = hc.content, style = Tnum)
                        }
                    }
                }
            } else {
                val d = deltaText(month)
                Text(
                    if (d != null) "${d.first} vs last month so far" else if (items.isEmpty()) "Nothing spent yet" else "Nothing spent last month",
                    fontSize = 14.sp, color = hc.soft,
                )
                Gap(12)
                Box(Modifier.clip(RoundedCornerShape(50)).background(hc.content.copy(alpha = 0.10f)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("Set a budget in Settings to see your progress", fontSize = 13.sp, color = hc.content)
                }
            }
        }

        // ---------- today / week / year: three tonal tiles ----------
        Gap(10)
        val onSky = Appearance.sky != null
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(figs[0], figs[1], figs[3]).forEachIndexed { i, f ->
                val cs = MaterialTheme.colorScheme
                val (fill, ink) = when {
                    onSky -> cardColor() to cs.onSurface
                    i == 0 -> cs.secondaryContainer to cs.onSecondaryContainer
                    i == 1 -> cs.tertiaryContainer to cs.onTertiaryContainer
                    else -> cardColor() to cs.onSurface
                }
                Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(fill).padding(horizontal = 14.dp, vertical = 14.dp)) {
                    Text(f.label, fontSize = 12.sp, color = ink.copy(alpha = 0.78f), maxLines = 1)
                    Text(moneyShort(f.value), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = ink, style = Tnum, maxLines = 1, softWrap = false)
                    // only say "up/down" when there is something to compare and something spent
                    val d = if (f.value < 0.005) null else deltaText(f)
                    if (d != null) Text(
                        d.first, fontSize = 12.sp, maxLines = 1, fontWeight = FontWeight.SemiBold,
                        color = if (d.second && d.first != "same") cs.error else ink.copy(alpha = 0.78f),
                    )
                }
            }
        }
        if (streak.current >= 1) {
            Gap(8)
            Box(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)).padding(horizontal = 14.dp, vertical = 7.dp)) {
                Text(
                    "No-spend streak: ${streak.current} day${if (streak.current > 1) "s" else ""}" +
                        (if (streak.thisMonth > streak.current) " · ${streak.thisMonth} this month" else ""),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        // ---------- quick add: the person's one-tap buttons ----------
        if (settings.presets.isNotEmpty()) {
            Gap(10)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Quick add", Modifier.weight(1f).padding(start = 4.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onEditButtons) { Text("Edit") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                settings.presets.forEach { p ->
                    val shape = RoundedCornerShape(16.dp)
                    Surface(
                        modifier = Modifier.clip(shape).combinedClickable(
                            onClick = {
                                val made = vm.addPreset(p, today, paidWith = settings.defaultPaidWith)
                                tick()
                                notify("Added ${p.name} · ${money(p.amount)}" + (vm.limitWarning(made)?.let { " · $it" } ?: "")) { vm.remove(made) }
                            },
                            // press and hold: kept out of the budget and totals
                            onLongClick = {
                                val made = vm.addPreset(p, today, unaccounted = true, paidWith = settings.defaultPaidWith)
                                tick()
                                notify("Added ${p.name} · ${money(p.amount)} · unaccounted") { vm.remove(made) }
                            },
                        ),
                        shape = shape,
                        color = if (Appearance.sky != null) cardColor() else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (Appearance.sky != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(p.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("  " + money(p.amount), fontSize = 13.sp, maxLines = 1, style = Tnum,
                                color = LocalContentColor.current.copy(alpha = 0.75f))
                        }
                    }
                }
            }
            Text(
                "Tap to add today. Press and hold to add as unaccounted.",
                Modifier.padding(start = 4.dp, top = 8.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ---------- recent ----------
        Gap(22)
        if (items.isEmpty()) {
            AppCard {
                Text("Nothing yet", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Tap + and type something like “coffee 4.50”. Your totals will appear here.", fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp)) {
                BlockTitle("Recent", Modifier.weight(1f))
                TextButton(onClick = onSeeAll) { Text("See all") }
            }
            val recent = remember(items) { items.sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.createdAt }).take(5) }
            Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                recent.forEachIndexed { i, e ->
                    Box(Modifier.clip(groupShape(i, recent.size)).background(cardColor())) {
                        ExpenseRow(
                            e,
                            "${e.category} · ${dateChipLabel(LocalDate.parse(e.date), today)}" +
                                (if (e.paidWith.isNotBlank()) " · ${e.paidWith}" else "") + extrasText(e) + (if (e.note.isNotBlank()) " · ${e.note}" else ""),
                        ) { editing = e }
                    }
                }
            }
        }

        // ---------- money in vs out this month ----------
        Gap(22)
        val monthStart = span.start
        val monthIncome = remember(income, today, monthStart) { income.inRange(monthStart, today.plusDays(1)).sortedByDescending { it.date } }
        val inTotal = monthIncome.sumOf { it.amount }
        val outTotal = remember(items, today, monthStart) { items.sumRange(monthStart, today.plusDays(1)) }
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BlockTitle(if (MonthStart.day > 1) "This month's money" else today.month.getDisplayName(TextStyle.FULL, Locale.US) + " money", Modifier.weight(1f))
                TextButton(onClick = { showIncomeDialog = true }) { Text("+ Add income") }
            }
            if (inTotal <= 0) {
                Text("Add your pay to see how much you keep each month.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val saved = inTotal - outTotal
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    listOf(Triple("In", inTotal, false), Triple("Spent", outTotal, false),
                        if (saved >= 0) Triple("Kept", saved, false) else Triple("Short", -saved, true)).forEach { (label, v, bad) ->
                        Column(Modifier.weight(1f)) {
                            Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(moneyShort(v), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, style = Tnum,
                                color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                Text(
                    if (saved >= 0) "You've kept ${(saved / inTotal * 100).roundToInt()}% of this month's income"
                    else "Spending is ahead of income this month",
                    fontSize = 13.sp,
                    color = if (saved >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                monthIncome.forEach { e ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${e.name} · ${Period.DAY.longLabel(LocalDate.parse(e.date))}", Modifier.weight(1f), fontSize = 14.sp)
                        Text("+" + money(e.amount), fontSize = 14.sp, color = MaterialTheme.colorScheme.primary, style = Tnum)
                        TextButton(onClick = {
                            vm.removeIncome(e)
                            notify("Removed ${e.name}") { vm.restoreIncome(e) }
                        }) { Text("✕") }
                    }
                }
            }
        }

        // ---------- savings goals ----------
        if (settings.goals.isNotEmpty()) {
            Gap(12)
            AppCard {
                BlockTitle("Savings goals")
                settings.goals.forEach { g ->
                    val frac = (g.saved / g.target).coerceIn(0.0, 1.0)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(g.name, Modifier.weight(1f), fontSize = 15.sp)
                        TextButton(onClick = { goalToFund = g }) { Text("+ Add") }
                    }
                    LinearProgressIndicator(
                        progress = { frac.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {}, gapSize = 0.dp,
                    )
                    Text(
                        "${money(g.saved)} of ${money(g.target)} · ${(frac * 100).roundToInt()}%" + if (g.saved >= g.target) " · reached!" else "",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }
        }

        // ---------- budget details ----------
        if (b != null) {
            Gap(12)
            AppCard {
                BlockTitle("Monthly budget")
                if (carried > 0.005) Text("Includes ${money(carried)} carried over from last month", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Gap(8)
                LinearProgressIndicator(
                    progress = { (b.spent / b.budget).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(50)),
                    color = if (b.left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {}, gapSize = 0.dp,
                )
                Gap(8)
                Text(
                    if (b.left >= 0) "About ${money(b.perDay)}/day for the next ${b.daysLeft} day${if (b.daysLeft > 1) "s" else ""}"
                    else "${money(-b.left)} over budget this month",
                    fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    color = if (b.left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                b.projected?.let { proj ->
                    Text("Month-end estimate (bills counted once): ${moneyShort(proj)}", fontSize = 13.sp,
                        color = if (proj > b.budget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ---------- category limits ----------
        val limits = remember(items, settings.limits, today, MonthStart.day) { limitStatuses(items, settings.limits, today) }
        if (limits.isNotEmpty()) {
            Gap(12)
            AppCard {
                BlockTitle("Category limits")
                limits.forEach { l ->
                    val color = when {
                        l.fraction > 1.0 -> MaterialTheme.colorScheme.error
                        l.fraction >= 0.8 -> LocalCaution.current
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CategoryTile(l.category, 28.dp)
                        Text(l.category, Modifier.weight(1f).padding(start = 10.dp), fontSize = 14.sp)
                        Text(
                            if (l.spent > l.limit) "${money(l.spent - l.limit)} over" else "${money(l.limit - l.spent)} left",
                            fontSize = 13.sp, color = color, fontWeight = FontWeight.Medium,
                        )
                    }
                    Gap(6)
                    LinearProgressIndicator(
                        progress = { l.fraction.toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = color, trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        drawStopIndicator = {}, gapSize = 0.dp,
                    )
                    Text("${money(l.spent)} of ${money(l.limit)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ---------- rewind ----------
        if (items.isNotEmpty()) {
            Gap(12)
            AppCard(Modifier.clip(RoundedCornerShape(22.dp)).clickable { showRewind = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BlockTitle("Rewind")
                        Text("Your month in numbers. Share it as an image.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Open ›", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // ---------- last month recap (first week of the month) ----------
        if (span.dayNumber <= 7) {
            val ms = span.start
            val pms = ms.minusMonths(1)
            val lastItems = remember(items, today, ms) { items.inRange(pms, ms) }
            if (lastItems.isNotEmpty()) {
                val lastTotal = lastItems.sumOf { it.amount }
                val before = remember(items, today, ms) { items.sumRange(pms.minusMonths(1), pms) }
                val top = remember(items, today, ms) {
                    lastItems.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }.maxByOrNull { it.value }
                }
                Gap(12)
                AppCard {
                    BlockTitle((if (MonthStart.day > 1) "Last month" else pms.month.getDisplayName(TextStyle.FULL, Locale.US)) + " recap")
                    Gap(6)
                    Text(money(lastTotal) + " spent", fontSize = 22.sp, fontWeight = FontWeight.Bold, style = Tnum)
                    if (before > 0.005) {
                        val pct = ((lastTotal - before) / before * 100).roundToInt()
                        Text(
                            when { pct == 0 -> "Same as the month before"; pct > 0 -> "▲ $pct% more than the month before"; else -> "▼ ${-pct}% less than the month before" },
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (top != null) Text("Biggest category: ${top.key} (${money(top.value)})", Modifier.padding(top = 4.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ---------- upcoming bills ----------
        if (settings.recurring.isNotEmpty()) {
            Gap(12)
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BlockTitle("Upcoming bills", Modifier.weight(1f))
                    TextButton(onClick = onOpenBills) { Text("Manage") }
                }
                val upcoming = remember(settings.recurring, today) { settings.recurring.map { it to it.nextDue() }.sortedBy { it.second } }
                upcoming.forEach { (r, due) ->
                    val days = ChronoUnit.DAYS.between(today, due)
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.name, fontSize = 15.sp)
                            Text(
                                when {
                                    days <= 0L -> "due today"
                                    days == 1L -> "due tomorrow"
                                    else -> "due ${Period.DAY.longLabel(due)} · in $days days"
                                },
                                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(money(r.amount), style = Tnum)
                    }
                }
                val stillToCome = settings.recurring.sumOf { it.amount * it.dueThrough(span.end.minusDays(1)).size }
                if (stillToCome > 0) Text("Still to come this month: ${money(stillToCome)}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                val subs = settings.recurring.filter { it.subscription }
                if (subs.isNotEmpty()) Text("Subscriptions: ${money(subs.sumOf { it.yearly })} a year", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // ---------- unaccounted (hidden unless switched on) ----------
        // the switch sits on top of its section, so the list opens right below it
        Gap(22)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cardColor())
                .clickable {
                    showUnaccounted = !showUnaccounted
                    unPrefs.edit().putBoolean("showUnaccounted", showUnaccounted).apply()
                }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Show unaccounted", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Spending kept out of your budget", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = showUnaccounted, onCheckedChange = {
                showUnaccounted = it
                unPrefs.edit().putBoolean("showUnaccounted", it).apply()
            })
        }
        if (showUnaccounted) {
            Gap(8)
            // which month the card shows: 0 = this month, 1 = last month, ...
            val unStart = monthStart.minusMonths(unMonthsBack.toLong())
            val unEnd = if (unMonthsBack == 0) today.plusDays(1) else unStart.plusMonths(1)
            val monthUn = remember(unaccounted, unStart, unEnd) {
                unaccounted.inRange(unStart, unEnd).sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.createdAt })
            }
            val oldest = remember(unaccounted) { unaccounted.minOfOrNull { it.date } }
            val canGoBack = oldest != null && oldest < unStart.toString()
            // money other people still owe you, from any month
            val owedOpen = remember(unaccounted) { unaccounted.filter { it.owedBy.isNotBlank() && !it.settled } }
            val owedEarlier = remember(owedOpen, today) { owedOpen.filter { it.date < monthStart.toString() }.sortedByDescending { it.date } }
            val paidBack = { e: Expense ->
                val done = vm.setSettled(e, true)
                notify("${e.owedBy} paid back ${money(e.amount)}") { vm.setSettled(done, false) }
            }
            val removeIt = { e: Expense ->
                vm.remove(listOf(e))
                notify("Removed ${e.name}") { vm.restore(listOf(e)) }
            }
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BlockTitle(
                        when (unMonthsBack) { 0 -> "Unaccounted this month"; 1 -> "Unaccounted last month"; else -> "Unaccounted" },
                        Modifier.weight(1f),
                    )
                    Text(money(monthUn.sumOf { it.amount }), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, style = Tnum)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { unMonthsBack++ }, enabled = canGoBack) { Text("‹ Earlier") }
                    Text(Period.MONTH.longLabel(unStart), Modifier.weight(1f), fontSize = 13.sp, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { unMonthsBack-- }, enabled = unMonthsBack > 0) { Text("Later ›") }
                }
                if (unMonthsBack == 0 && owedOpen.isNotEmpty()) {
                    Text("Owed to you: ${money(owedOpen.sumOf { it.amount })}", Modifier.padding(top = 4.dp), fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text(owedOpen.groupBy { it.owedBy }.map { (n, l) -> "$n ${money(l.sumOf { it.amount })}" }.joinToString(" · "),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (monthUn.isEmpty()) {
                    Text(if (unMonthsBack == 0) "Nothing unaccounted this month." else "Nothing unaccounted in ${Period.MONTH.longLabel(unStart)}.", Modifier.padding(top = 6.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    monthUn.forEach { e -> UnaccountedRow(e, { editing = e }, { paidBack(e) }, { removeIt(e) }) }
                }
                if (unMonthsBack == 0 && owedEarlier.isNotEmpty()) {
                    Text("Still owed from earlier", Modifier.padding(top = 10.dp), fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    owedEarlier.forEach { e -> UnaccountedRow(e, { editing = e }, { paidBack(e) }, { removeIt(e) }) }
                }
                Text("Not counted in your budget or totals.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }

        BottomSpace() // room for the floating bar and the + button
    }

    EditEntryHost(vm, notify, editing) { editing = null }

    if (showRewind) RewindDialog(items) { showRewind = false }

    if (showProfile) AlertDialog(
        onDismissRequest = { showProfile = false },
        title = { Text(if (local) name.ifBlank { "Your budget" } else user?.displayName?.takeIf { it.isNotBlank() } ?: "Your account") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Avatar(user?.photoUrl?.toString(), name.firstOrNull() ?: user?.email?.firstOrNull() ?: '?', 72.dp)
                Gap(12)
                Text(if (local) "Kept on this phone only" else user?.email.orEmpty(), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { showProfile = false; onOpenProfile() }) { Text("Settings") } },
        dismissButton = {
            if (local) TextButton(onClick = { showProfile = false }) { Text("Close") }
            else TextButton(onClick = { showProfile = false; (context as? Activity)?.let { a -> scope.launch { Auth.signOut(a) } } }) { Text("Sign out") }
        },
    )

    if (showIncomeDialog) AmountDialog(
        title = "Add income", confirmLabel = "Add",
        nameLabel = "What is it?", initialName = "Salary", showDate = true,
        onDismiss = { showIncomeDialog = false },
        onConfirm = { name, amount, d ->
            val e = vm.addIncome(name, amount, d)
            showIncomeDialog = false
            notify("Added income · ${money(amount)}") { vm.removeIncome(e) }
        },
    )
    goalToFund?.let { g ->
        AmountDialog(
            title = "Add to ${g.name}", confirmLabel = "Save",
            hint = "Saved so far: ${money(g.saved)}. Use a minus (e.g. -50) to take money out.",
            allowNegative = true,
            onDismiss = { goalToFund = null },
            onConfirm = { _, amount, _ ->
                vm.addToGoal(g.id, amount)
                goalToFund = null
                notify(if (amount > 0) "Added ${money(amount)} to ${g.name}" else "Took ${money(-amount)} from ${g.name}", null)
            },
        )
    }
}

/** One unaccounted entry: what it was, who owes it (if anyone), the amount, and its buttons. Tap the row to edit it. */
@Composable
private fun UnaccountedRow(e: Expense, onEdit: () -> Unit, onPaidBack: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onEdit), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text("${e.name} · ${Period.DAY.longLabel(LocalDate.parse(e.date))}", fontSize = 14.sp)
            if (e.paidWith.isNotBlank()) Text(e.paidWith, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (e.owedBy.isNotBlank()) Text(
                if (e.settled) "${e.owedBy} paid you back" else "${e.owedBy} owes you",
                fontSize = 12.sp,
                color = if (e.settled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
        }
        Text(money(e.amount), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, style = Tnum)
        if (e.owedBy.isNotBlank() && !e.settled) TextButton(onClick = onPaidBack) { Text("Paid back") }
        TextButton(onClick = onRemove) { Text("✕") }
    }
}
