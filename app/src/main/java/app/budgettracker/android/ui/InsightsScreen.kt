package app.budgettracker.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.Categories
import app.budgettracker.android.data.MonthStart
import app.budgettracker.android.data.PaidWith
import app.budgettracker.android.data.Period
import app.budgettracker.android.data.headlineFigures
import app.budgettracker.android.data.inRange
import app.budgettracker.android.data.money
import app.budgettracker.android.data.moneyShort
import app.budgettracker.android.data.sumRange
import app.budgettracker.android.data.tagTotals
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt


/** "▲ 12%" or "▼ 8%" for [now] against [before]; null when there is nothing to compare with. */
private fun change(now: Double, before: Double): Pair<String, Boolean>? {
    if (before < 0.005) return null
    val pct = ((now - before) / before * 100).roundToInt()
    return when {
        pct == 0 -> "same" to false
        pct > 0 -> "▲ $pct%" to true
        else -> "▼ ${-pct}%" to false
    }
}

@Composable
private fun ChangePill(c: Pair<String, Boolean>?) {
    val up = c?.second == true
    val fg = when {
        c == null || c.first == "same" -> MaterialTheme.colorScheme.onSurfaceVariant
        up -> LocalEmber.current.over
        else -> LocalEmber.current.good
    }
    Box(Modifier.clip(RoundedCornerShape(50)).background(fg.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(c?.first ?: "–", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, style = Tnum)
    }
}

@Composable
fun InsightsScreen(vm: BudgetViewModel, notify: Notify, onOpenBills: () -> Unit = {}, onOpenBudget: () -> Unit = {}) {
    val allItems by vm.items.collectAsStateWithLifecycle()
    val today = rememberToday()
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var anchorStr by rememberSaveable { mutableStateOf(Period.MONTH.start(today).toString()) }
    var catIdx by rememberSaveable { mutableStateOf(0) }
    var cmpIdx by rememberSaveable { mutableStateOf(0) }
    // back to the start of its period, in case the month's first day was changed in Settings
    val anchor = period.start(LocalDate.parse(anchorStr))
    val current = period.start(today)
    val categoryOptions = listOf("All categories") + Categories.names
    val cat = if (catIdx == 0) null else categoryOptions.getOrNull(catIdx)
    // everything below works on the chosen category only (or all of them)
    val items = remember(allItems, cat) { if (cat == null) allItems else allItems.filter { it.category == cat } }

    // ---------- chart buckets: end at the current period unless the selection is further back ----------
    val n = period.bars.toLong()
    val end = if (anchor < period.step(current, -(n - 1))) period.step(anchor, n / 2) else current
    val bars = remember(items, period, end, MonthStart.day) {
        (n - 1 downTo 0).map { i ->
            val a = period.step(end, -i)
            Bar(a, period.shortLabel(a), items.sumRange(a, period.step(a, 1)))
        }
    }.let { all ->
        // no row of empty bars before the first entry: start there, but keep at least four and the chosen one
        val first = all.indexOfFirst { it.value > 0 || it.key == anchor }.takeIf { it >= 0 } ?: 0
        all.drop(minOf(first, all.size - 4))
    }

    val until = period.step(anchor, 1)
    val list = remember(items, anchor, until) { items.inRange(anchor, until) }
    val total = list.sumOf { it.amount }

    // ---------- the period to compare with ----------
    val prevStart = if (cmpIdx == 0) period.step(anchor, -1) else period.start(anchor.minusYears(1))
    val prevTotal = remember(items, prevStart, period) { items.sumRange(prevStart, period.step(prevStart, 1)) }
    val periodWord = period.label.lowercase()
    val cmpOptions = listOf("Previous $periodWord", "Same $periodWord last year")

    // cards about the current month only make sense while looking at it
    val thisMonth = period == Period.MONTH && anchor == current && cat == null

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        PageTitle("Insights", Modifier.padding(start = 4.dp, top = 12.dp))
        Gap(14)
        ConnectedButtonGroup(
            Period.entries.map { it.label }, Period.entries.indexOf(period),
            { i -> val p = Period.entries[i]; period = p; anchorStr = p.start(anchor).toString() },
            height = 44.dp, fontSize = 14,
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { anchorStr = period.step(anchor, -1).toString() }, Modifier.semantics { contentDescription = "Earlier" }) {
                PathIcon(Icons24.BACK, MaterialTheme.colorScheme.onSurface, 20.dp, 2.2f)
            }
            Text(period.longLabel(anchor), Modifier.weight(1f).clip(RoundedCornerShape(50)).clickable(onClickLabel = "Back to now") { anchorStr = current.toString() }.padding(vertical = 10.dp),
                textAlign = TextAlign.Center, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { anchorStr = period.step(anchor, 1).toString() }, Modifier.semantics { contentDescription = "Later" }, enabled = anchor < current) {
                PathIcon(Icons24.CHEVRON, if (anchor < current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, 20.dp, 2.2f)
            }
        }

        // ---------- where it went (only when looking at everything) ----------
        if (cat == null) {
            Gap(8)
            val cats = list.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }.entries.sortedByDescending { it.value }
            if (cats.isEmpty()) EmptyState(Icons24.BARS, "Nothing spent", "There is no spending in this period yet.")
            else {
                Donut(cats.map { chartColor(it.key) to it.value }, Modifier.align(Alignment.CenterHorizontally).size(216.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(moneyShort(total), fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp, style = Tnum, maxLines = 1)
                        Text("${list.size} entr${if (list.size == 1) "y" else "ies"}", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Gap(20)
                cats.forEach { (c, v) ->
                    // tap one to look at that category alone
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { catIdx = categoryOptions.indexOf(c).coerceAtLeast(0) }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(12.dp).clip(RoundedCornerShape(4.dp)).background(chartColor(c)))
                        Text(c, Modifier.weight(1f).padding(start = 12.dp), fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        Text("${if (total > 0) (v / total * 100).roundToInt() else 0}%", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(money(v), Modifier.width(100.dp), textAlign = TextAlign.End, fontSize = 16.sp, fontWeight = FontWeight.Bold, style = Tnum, maxLines = 1)
                    }
                }
            }
            Gap(20)
        }
        if (thisMonth) {
            BudgetCards(vm, onOpenBudget)
            Gap(28)
        }

        // ---------- over time ----------
        BlockTitle(cat ?: "Over time", Modifier.padding(horizontal = 2.dp))
        Gap(10)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterDropdown("Category", categoryOptions, catIdx.coerceIn(0, categoryOptions.lastIndex), { catIdx = it }, Modifier.weight(1f))
            FilterDropdown("Compare with", cmpOptions, cmpIdx, { cmpIdx = it }, Modifier.weight(1f))
        }
        Gap(10)
        // ---------- headline + chart ----------
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        AppCard(padding = 20.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(money(total), Modifier.weight(1f), fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp,
                    style = Tnum, maxLines = 1)
                ChangePill(change(total, prevTotal))
            }
            Text(
                "vs ${money(prevTotal)} in ${period.longLabel(prevStart)}", fontSize = 13.sp,
                color = quiet,
            )
            Gap(12)
            BarChart(bars, anchor, { anchorStr = it.toString() }, ::moneyShort, idleColor = LocalEmber.current.track)
            Gap(10)
            // ---------- quick facts ----------
            val byDay = list.groupBy { it.date }.mapValues { (_, v) -> v.sumOf { it.amount } }
            val lastDay = if (until > today.plusDays(1)) today.plusDays(1) else until
            val days = ChronoUnit.DAYS.between(anchor, lastDay).toInt().coerceAtLeast(0)
            val facts = buildList {
                add("${list.size} entr${if (list.size == 1) "y" else "ies"}")
                if (period != Period.DAY && days > 0) {
                    add("avg ${money(total / days)}/day")
                    val noSpend = days - byDay.size
                    add("$noSpend no-spend day${if (noSpend == 1) "" else "s"}")
                    byDay.maxByOrNull { it.value }?.let { (d, v) -> add("biggest: ${money(v)} on ${Period.DAY.longLabel(LocalDate.parse(d))}") }
                }
            }
            Text(facts.joinToString("  ·  "), fontSize = 13.sp, color = quiet)
        }

        // ---------- compare periods ----------
        Gap(12)
        val figs = remember(items, today) { headlineFigures(items, today) }
        AppCard {
            BlockTitle((cat ?: "All spending") + ": compare periods")
            Text("The same stretch of the earlier period, so far.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Text("", Modifier.weight(1.1f))
                Text("Now", Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Before", Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.width(72.dp))
            }
            figs.forEachIndexed { i, f ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(f.label, Modifier.weight(1.1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(moneyShort(f.value), Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = Tnum)
                    Text(moneyShort(f.previous), Modifier.weight(1f), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, style = Tnum)
                    Box(Modifier.width(72.dp), contentAlignment = Alignment.CenterEnd) { ChangePill(change(f.value, f.previous)) }
                }
                if (i < figs.size - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        // ---------- category mix (once there is more than one period to compare) ----------
        if (cat == null && bars.count { it.value > 0 } > 1) {
            Gap(12)
            AppCard {
                BlockTitle("Category mix over time")
                Text("Each bar is split by category.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Gap(10)
                val colors = Categories.names.associateWith { chartColor(it) }
                val stack = remember(allItems, bars, period, anchor, colors) {
                    bars.map { b ->
                        val byCat = allItems.inRange(b.key, period.step(b.key, 1)).groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }
                        StackBar(b.label, colors.mapNotNull { (c, color) -> byCat[c]?.let { color to it } }, b.key == anchor)
                    }
                }
                StackedBars(stack)
            }
        }

        // ---------- top items ----------
        Gap(12)
        AppCard {
            BlockTitle("Top items")
            val tops = list.groupBy { it.name.lowercase() }.values
                .map { g -> Triple(g.first().name, g.size, g.sumOf { it.amount }) }
                .sortedByDescending { it.third }.take(10)
            if (tops.isEmpty()) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
            tops.forEachIndexed { i, (name, count, sum) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(name, Modifier.weight(1f))
                    Text("×$count", Modifier.width(56.dp), textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(money(sum), Modifier.width(96.dp), textAlign = TextAlign.End, style = Tnum)
                }
                if (i < tops.size - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        // ---------- paid with (only once something in this period has a payment method) ----------
        val byPay = remember(list) {
            if (list.none { it.paidWith.isNotBlank() }) emptyList()
            else list.groupBy { it.paidWith.ifBlank { PaidWith.NOT_SET } }
                .map { (k, v) -> Triple(k, v.size, v.sumOf { it.amount }) }.sortedByDescending { it.third }
        }
        if (byPay.isNotEmpty()) {
            Gap(12)
            AppCard {
                BlockTitle("Paid with")
                val topPay = byPay.first().third.coerceAtLeast(0.01)
                byPay.forEach { (method, count, sum) ->
                    val muted = method == PaidWith.NOT_SET
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("$method  ×$count", fontSize = 14.sp, maxLines = 1,
                                color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            Gap(4)
                            FillBar((sum / topPay).toFloat(), if (muted) MaterialTheme.colorScheme.outline else payColor(method))
                        }
                        Column(Modifier.width(84.dp), horizontalAlignment = Alignment.End) {
                            Text(money(sum), fontSize = 14.sp, style = Tnum)
                            Text(if (total > 0) "${(sum / total * 100).roundToInt()}%" else "0%", fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // ---------- tags ----------
        val tagSums = remember(allItems) { tagTotals(allItems) }
        if (tagSums.isNotEmpty() && cat == null) {
            Gap(12)
            TagsCard(vm, notify, tagSums)
        }

        if (thisMonth) {
            Gap(12)
            MoneyCards(vm, notify, onOpenBills)
        }
        BottomSpace()
    }
}
