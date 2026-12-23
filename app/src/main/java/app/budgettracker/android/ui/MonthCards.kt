package app.budgettracker.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.Goal
import app.budgettracker.android.data.LimitStatus
import app.budgettracker.android.data.MonthStart
import app.budgettracker.android.data.Period
import app.budgettracker.android.data.budgetMonthOf
import app.budgettracker.android.data.budgetStatus
import app.budgettracker.android.data.carryIn
import app.budgettracker.android.data.effectiveBudget
import app.budgettracker.android.data.inRange
import app.budgettracker.android.data.limitStatuses
import app.budgettracker.android.data.money
import app.budgettracker.android.data.moneyShort
import app.budgettracker.android.data.monthSpan
import app.budgettracker.android.data.sumRange
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

// Cards about the current month, shown in Insights: they were on Home before 1.2.0.

/** A plain bar, filled up to [fraction]. */
@Composable
fun FillBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(LocalEmber.current.track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(color))
    }
}

/** Where the month is heading, and how each category is doing against its limit. */
@Composable
fun BudgetCards(vm: BudgetViewModel, onOpenBudget: () -> Unit) {
    val items by vm.items.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val today = rememberToday()
    val e = LocalEmber.current
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val month = budgetMonthOf(today)
    val budget = remember(items, settings, today) { effectiveBudget(settings, items, month) }
    val carried = remember(items, settings, today) { if (budget > 0) carryIn(settings, items, month) else 0.0 }
    val b = remember(items, budget, settings.recurring, today) { budgetStatus(items, budget, today, settings.recurring) }

    AppCard(padding = 20.dp) {
        if (b == null) {
            BlockTitle("No budget yet")
            Text("Set one to see what's left and where the month is heading.", Modifier.padding(top = 4.dp), fontSize = 14.sp, color = quiet)
            TextButton(onClick = onOpenBudget) { Text("Set a budget") }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (b.projected != null) "Month-end estimate" else if (b.left < 0) "Over budget" else "Left this month", fontSize = 14.sp, color = quiet)
                    Text(moneyShort(b.projected ?: kotlin.math.abs(b.left)), fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.9).sp, style = Tnum, maxLines = 1)
                }
                Text(
                    if (b.left >= 0) "${moneyShort(b.perDay)} a day\nfor ${b.daysLeft} day${if (b.daysLeft == 1) "" else "s"}"
                    else "${moneyShort(-b.left)} over\nwith ${b.daysLeft} day${if (b.daysLeft == 1) "" else "s"} to go",
                    fontSize = 14.sp, color = if (b.left < 0) e.over else quiet, fontWeight = if (b.left < 0) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
            Gap(12)
            FillBar((b.spent / b.budget).toFloat(), if (b.left < 0) MaterialTheme.colorScheme.primary else e.good)
            Text(
                "${moneyShort(b.spent)} of ${moneyShort(b.budget)}" + (if (carried > 0.005) ", including ${money(carried)} carried over" else "") +
                    (if (b.projected != null) ". Bills are counted once." else ""),
                Modifier.padding(top = 8.dp), fontSize = 13.sp, color = quiet,
            )
        }
    }

    val limits = remember(items, settings.limits, today, MonthStart.day) { limitStatuses(items, settings.limits, today) }
    if (limits.isNotEmpty()) {
        Gap(26)
        Column(Modifier.padding(horizontal = 2.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            BlockTitle("Limits")
            limits.forEach { LimitRow(it) }
        }
    }
}

/** How a category is doing against its limit. */
@Composable
fun LimitRow(l: LimitStatus, modifier: Modifier = Modifier) {
    val e = LocalEmber.current
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val over = l.spent > l.limit
    val ink = when { over -> e.over; l.fraction >= 0.8 -> e.caution; else -> quiet }
    val bar = when { over -> MaterialTheme.colorScheme.primary; l.fraction >= 0.8 -> e.caution; else -> e.good }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        CategoryTile(l.category, 46.dp)
        Column(Modifier.weight(1f)) {
            Row {
                Text(l.category, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(if (over) "${money(l.spent - l.limit)} over" else "${money(l.limit - l.spent)} left",
                    fontSize = 15.sp, color = ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            FillBar(l.fraction.toFloat(), bar, Modifier.padding(vertical = 7.dp))
            Text("${money(l.spent)} of ${money(l.limit)}", fontSize = 13.sp, color = quiet, style = Tnum)
        }
    }
}

/** Bills to come, money in against money out, savings goals, last month's recap and Rewind. */
@Composable
fun MoneyCards(vm: BudgetViewModel, notify: Notify, onOpenBills: () -> Unit) {
    val items by vm.items.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val income by vm.income.collectAsStateWithLifecycle()
    val today = rememberToday()
    val span = monthSpan(today)
    val e = LocalEmber.current
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    var addingIncome by remember { mutableStateOf(false) }
    var goalToFund by remember { mutableStateOf<Goal?>(null) }
    var showRewind by remember { mutableStateOf(false) }

    // ---------- upcoming bills ----------
    if (settings.recurring.isNotEmpty()) {
        AppCard(padding = 20.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BlockTitle("Upcoming bills", Modifier.weight(1f))
                TextButton(onClick = onOpenBills) { Text("Manage") }
            }
            val upcoming = remember(settings.recurring, today) { settings.recurring.map { it to it.nextDue() }.sortedBy { it.second } }
            upcoming.forEach { (r, due) ->
                val days = ChronoUnit.DAYS.between(today, due)
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            when {
                                days <= 0L -> "Due today"
                                days == 1L -> "Due tomorrow"
                                else -> "Due ${Period.DAY.longLabel(due)}, in $days days"
                            },
                            fontSize = 14.sp, color = quiet,
                        )
                    }
                    Text(money(r.amount), fontWeight = FontWeight.Bold, style = Tnum)
                }
            }
            val stillToCome = settings.recurring.sumOf { it.amount * it.dueThrough(span.end.minusDays(1)).size }
            if (stillToCome > 0) Text("Still to come this month: ${money(stillToCome)}", Modifier.padding(top = 4.dp), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            val subs = settings.recurring.filter { it.subscription }
            if (subs.isNotEmpty()) Text("Subscriptions: ${money(subs.sumOf { it.yearly })} a year", fontSize = 14.sp, color = quiet)
        }
        Gap(12)
    }

    // ---------- money in vs out this month ----------
    val monthIncome = remember(income, today, span.start) { income.inRange(span.start, today.plusDays(1)).sortedByDescending { it.date } }
    val inTotal = monthIncome.sumOf { it.amount }
    val outTotal = remember(items, today, span.start) { items.sumRange(span.start, today.plusDays(1)) }
    AppCard(padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BlockTitle("Income", Modifier.weight(1f))
            TextButton(onClick = { addingIncome = true }) { Text("Add income") }
        }
        if (inTotal <= 0) {
            Text("Add your pay to see how much you keep each month.", fontSize = 14.sp, color = quiet)
        } else {
            val saved = inTotal - outTotal
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                listOf(Triple("In", inTotal, false), Triple("Spent", outTotal, false),
                    if (saved >= 0) Triple("Kept", saved, false) else Triple("Short", -saved, true)).forEach { (label, v, bad) ->
                    Column(Modifier.weight(1f)) {
                        Text(label, fontSize = 14.sp, color = quiet)
                        Text(moneyShort(v), fontSize = 20.sp, fontWeight = FontWeight.Bold, style = Tnum, maxLines = 1,
                            color = if (bad) e.over else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Text(
                if (saved >= 0) "You've kept ${(saved / inTotal * 100).roundToInt()}% of this month's income"
                else "Spending is ahead of income this month",
                fontSize = 14.sp, color = if (saved >= 0) e.good else e.over,
            )
            monthIncome.forEach { x ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${x.name}, ${Period.DAY.longLabel(LocalDate.parse(x.date))}", Modifier.weight(1f), fontSize = 14.sp)
                    Text("+" + money(x.amount), fontSize = 14.sp, color = e.good, style = Tnum)
                    TextButton(onClick = {
                        vm.removeIncome(x)
                        notify("Removed ${x.name}") { vm.restoreIncome(x) }
                    }) { Text("✕") }
                }
            }
        }
    }

    // ---------- savings goals ----------
    if (settings.goals.isNotEmpty()) {
        Gap(12)
        AppCard(padding = 20.dp) {
            BlockTitle("Savings goals")
            settings.goals.forEach { g ->
                val frac = (g.saved / g.target).coerceIn(0.0, 1.0)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(g.name, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { goalToFund = g }) { Text("Add money") }
                }
                FillBar(frac.toFloat(), e.good)
                Text(
                    "${money(g.saved)} of ${money(g.target)}, ${(frac * 100).roundToInt()}%" + if (g.saved >= g.target) ". Reached!" else "",
                    Modifier.padding(top = 6.dp, bottom = 6.dp), fontSize = 13.sp, color = quiet,
                )
            }
        }
    }

    // ---------- last month's recap (first week of the month) ----------
    if (span.dayNumber <= 7) {
        val from = span.start.minusMonths(1)
        val lastItems = remember(items, span.start) { items.inRange(from, span.start) }
        if (lastItems.isNotEmpty()) {
            val lastTotal = lastItems.sumOf { it.amount }
            val before = remember(items, span.start) { items.sumRange(from.minusMonths(1), from) }
            val top = lastItems.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amount } }.maxByOrNull { it.value }
            Gap(12)
            AppCard(padding = 20.dp) {
                BlockTitle((if (MonthStart.day > 1) "Last month" else from.month.getDisplayName(TextStyle.FULL, Locale.US)) + " recap")
                Text("${money(lastTotal)} spent", Modifier.padding(top = 4.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, style = Tnum)
                if (before > 0.005) {
                    val pct = ((lastTotal - before) / before * 100).roundToInt()
                    Text(
                        when { pct == 0 -> "Same as the month before"; pct > 0 -> "$pct% more than the month before"; else -> "${-pct}% less than the month before" },
                        fontSize = 14.sp, color = quiet,
                    )
                }
                if (top != null) Text("Biggest category: ${top.key} (${money(top.value)})", fontSize = 14.sp, color = quiet)
            }
        }
    }

    // ---------- rewind ----------
    if (items.isNotEmpty()) {
        Gap(12)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cardColor()).clickable { showRewind = true }.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                BlockTitle("Rewind")
                Text("Your month in numbers, ready to share", fontSize = 14.sp, color = quiet)
            }
            PathIcon(Icons24.CHEVRON, quiet, 18.dp, 2.2f)
        }
    }

    if (showRewind) RewindDialog(items) { showRewind = false }
    if (addingIncome) AmountDialog(
        title = "Add income", confirmLabel = "Add",
        nameLabel = "What is it?", initialName = "Salary", showDate = true,
        onDismiss = { addingIncome = false },
        onConfirm = { name, amount, d ->
            val made: Expense = vm.addIncome(name, amount, d)
            addingIncome = false
            notify("Added income · ${money(amount)}") { vm.removeIncome(made) }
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
