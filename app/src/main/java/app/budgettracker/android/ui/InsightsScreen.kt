package app.budgettracker.android.ui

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
        up -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    Box(Modifier.clip(RoundedCornerShape(50)).background(fg.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(c?.first ?: "–", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, style = Tnum)
    }
}

@Composable
fun InsightsScreen(vm: BudgetViewModel, notify: Notify) {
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
    }

    val until = period.step(anchor, 1)
    val list = remember(items, anchor, until) { items.inRange(anchor, until) }
    val total = list.sumOf { it.amount }

    // ---------- the period to compare with ----------
    val prevStart = if (cmpIdx == 0) period.step(anchor, -1) else period.start(anchor.minusYears(1))
    val prevTotal = remember(items, prevStart, period) { items.sumRange(prevStart, period.step(prevStart, 1)) }
    val periodWord = period.label.lowercase()
    val cmpOptions = listOf("Previous $periodWord", "Same $periodWord last year")

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        PageTitle("Insights", Modifier.padding(start = 4.dp, top = 20.dp))
        Gap(12)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterDropdown("Category", categoryOptions, catIdx.coerceIn(0, categoryOptions.lastIndex), { catIdx = it }, Modifier.weight(1f))
            FilterDropdown("Compare with", cmpOptions, cmpIdx, { cmpIdx = it }, Modifier.weight(1f))
        }
        Gap(8)
        ConnectedButtonGroup(
            Period.entries.map { it.label }, Period.entries.indexOf(period),
            { i -> val p = Period.entries[i]; period = p; anchorStr = p.start(anchor).toString() },
            height = 44.dp, fontSize = 13,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { anchorStr = period.step(anchor, -1).toString() }) { Text("‹", fontSize = 22.sp) }
            Text(period.longLabel(anchor), Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { anchorStr = period.step(anchor, 1).toString() }, enabled = anchor < current) { Text("›", fontSize = 22.sp) }
            TextButton(onClick = { anchorStr = current.toString() }) { Text("Now") }
        }

        // ---------- headline + chart (tonal hero card) ----------
        val hc = heroColors()
        HeroCard {
            Text((cat ?: "All spending") + " · " + period.longLabel(anchor), fontSize = 13.sp, color = hc.soft)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(money(total), Modifier.weight(1f), fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp,
                    color = hc.content, style = Tnum, maxLines = 1)
                ChangePill(change(total, prevTotal))
            }
            Text(
                "vs ${money(prevTotal)} in ${period.longLabel(prevStart)}", fontSize = 13.sp,
                color = hc.soft,
            )
            Gap(12)
            BarChart(bars, anchor, { anchorStr = it.toString() }, ::moneyShort, barColor = hc.accent, idleColor = hc.track)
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
            Text(facts.joinToString("  ·  "), fontSize = 13.sp, color = hc.soft)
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

        // ---------- categories (only when looking at everything) ----------
        if (cat == null) {
            Gap(12)
            AppCard {
                BlockTitle("Category mix over time")
                Text("Each bar is split by category.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Gap(10)
                val stack = remember(allItems, bars, period, anchor) {
                    bars.map { b ->
                        val byCat = allItems.inRange(b.key, period.step(b.key, 1)).groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }
                        StackBar(b.label, Categories.names.mapNotNull { c -> byCat[c]?.let { catColor(c) to it } }, b.key == anchor)
                    }
                }
                StackedBars(stack)
            }
            Gap(12)
            AppCard {
                BlockTitle("By category")
                Gap(4)
                val cats = list.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }.entries.sortedByDescending { it.value }
                if (cats.isEmpty()) EmptyState(Icons24.BARS, "Nothing spent", "There is no spending in this period yet.")
                else Donut(cats.map { catColor(it.key) to it.value }, Modifier.align(Alignment.CenterHorizontally).size(160.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(moneyShort(total), fontSize = 20.sp, fontWeight = FontWeight.Bold, style = Tnum)
                        Text("total", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Gap(8)
                val top = cats.firstOrNull()?.value ?: 1.0
                cats.forEach { (c, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        CategoryTile(c, 32.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(c, fontSize = 14.sp, maxLines = 1)
                            Gap(4)
                            LinearProgressIndicator(
                                progress = { (v / top).toFloat() },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                                color = catColor(c), trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                drawStopIndicator = {}, gapSize = 0.dp,
                            )
                        }
                        Column(Modifier.width(84.dp), horizontalAlignment = Alignment.End) {
                            Text(money(v), fontSize = 14.sp, style = Tnum)
                            Text(if (total > 0) "${(v / total * 100).roundToInt()}%" else "0%", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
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
                            LinearProgressIndicator(
                                progress = { (sum / topPay).toFloat() },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                                color = if (muted) MaterialTheme.colorScheme.outline else payColor(method),
                                trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {}, gapSize = 0.dp,
                            )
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

        // room for the floating bar, so the last card never hides behind it
        BottomSpace()
    }
}
