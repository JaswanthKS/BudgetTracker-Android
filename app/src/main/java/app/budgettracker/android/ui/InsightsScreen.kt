package app.budgettracker.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import app.budgettracker.android.data.Period
import app.budgettracker.android.data.inRange
import app.budgettracker.android.data.money
import app.budgettracker.android.data.moneyShort
import app.budgettracker.android.data.sumRange
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(vm: BudgetViewModel) {
    val items by vm.items.collectAsStateWithLifecycle()
    val today = rememberToday()
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var anchorStr by rememberSaveable { mutableStateOf(Period.MONTH.start(today).toString()) }
    val anchor = LocalDate.parse(anchorStr)
    val current = period.start(today)

    // ---------- chart buckets: end at the current period unless the selection is further back ----------
    val n = period.bars.toLong()
    val end = if (anchor < period.step(current, -(n - 1))) period.step(anchor, n / 2) else current
    val bars = remember(items, period, end) {
        (n - 1 downTo 0).map { i ->
            val a = period.step(end, -i)
            Bar(a, period.shortLabel(a), items.sumRange(a, period.step(a, 1)))
        }
    }

    val until = period.step(anchor, 1)
    val list = remember(items, anchor, until) { items.inRange(anchor, until) }
    val total = list.sumOf { it.amount }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Period.entries.forEach { p ->
                FilterChip(
                    selected = p == period,
                    onClick = { period = p; anchorStr = p.start(anchor).toString() },
                    label = { Text(p.label) },
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { anchorStr = period.step(anchor, -1).toString() }) { Text("‹", fontSize = 22.sp) }
            Text(period.longLabel(anchor), Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { anchorStr = period.step(anchor, 1).toString() }, enabled = anchor < current) { Text("›", fontSize = 22.sp) }
            TextButton(onClick = { anchorStr = current.toString() }) { Text("Now") }
        }
        Gap(8)
        BarChart(bars, anchor, { anchorStr = it.toString() }, ::moneyShort)

        Gap(20)
        Text(money(total), fontSize = 36.sp, fontWeight = FontWeight.Medium)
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
        Text(facts.joinToString("  ·  "), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        // ---------- categories ----------
        Gap(24)
        SectionTitle("By category")
        Gap(8)
        val cats = list.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }.entries.sortedByDescending { it.value }
        if (cats.isEmpty()) Text("Nothing spent in this period.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        val top = cats.firstOrNull()?.value ?: 1.0
        cats.forEach { (c, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(c, Modifier.width(118.dp), fontSize = 14.sp, maxLines = 1)
                LinearProgressIndicator(
                    progress = { (v / top).toFloat() },
                    modifier = Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(50)),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    drawStopIndicator = {}, gapSize = 0.dp,
                )
                Column(Modifier.width(84.dp), horizontalAlignment = Alignment.End) {
                    Text(money(v), fontSize = 14.sp)
                    Text(if (total > 0) "${(v / total * 100).roundToInt()}%" else "0%", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ---------- top items ----------
        Gap(24)
        SectionTitle("Top items")
        Gap(4)
        val tops = list.groupBy { it.name.lowercase() }.values
            .map { g -> Triple(g.first().name, g.size, g.sumOf { it.amount }) }
            .sortedByDescending { it.third }.take(10)
        if (tops.isEmpty()) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
        tops.forEach { (name, count, sum) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(name, Modifier.weight(1f))
                Text("×$count", Modifier.width(56.dp), textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(sum), Modifier.width(96.dp), textAlign = TextAlign.End)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Gap(24)
    }
}
