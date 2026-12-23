package app.budgettracker.android.ui

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import app.budgettracker.android.data.CalendarMonth
import app.budgettracker.android.data.groupRepeats
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.budgettracker.android.data.CalendarDay
import app.budgettracker.android.data.DAY_HEADER_FMT
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.money
import app.budgettracker.android.data.tinyAmount
import java.time.LocalDate

/** One month: stronger color costs more, a tick means nothing was spent, a dot means a bill is coming. Tap a day to see it. */
@Composable
fun CalendarPane(
    items: List<Expense>, cal: CalendarMonth, picked: LocalDate, today: LocalDate,
    onPick: (LocalDate) -> Unit, onAdd: (LocalDate) -> Unit, onEdit: (Expense) -> Unit,
) {
    val pickedText = picked.toString()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 3.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val boxes: List<CalendarDay?> = List(cal.lead) { null } + cal.days
            boxes.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    week.forEach { d ->
                        if (d == null) Spacer(Modifier.weight(1f))
                        else DayBox(d, d.date == picked, d.date == today, Modifier.weight(1f)) { onPick(d.date) }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        // ---------- the chosen day ----------
        val dayItems = remember(items, pickedText) { items.filter { it.date == pickedText }.sortedByDescending { it.createdAt } }
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 22.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(picked.format(DAY_HEADER_FMT), Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (dayItems.isNotEmpty()) Text(money(dayItems.sumOf { it.amount }), fontSize = 16.sp, fontWeight = FontWeight.Bold, style = Tnum)
        }
        groupRepeats(dayItems).forEach { g ->
            key(g.key) {
                GroupedRow(g, { e -> e.category + (if (e.paidWith.isNotBlank()) " · ${e.paidWith}" else "") + extrasText(e) +
                    (if (e.note.isNotBlank()) " · ${e.note}" else "") }, onEdit)
            }
        }
        val bills = cal.days.firstOrNull { it.date == picked }?.bills.orEmpty()
        if (bills.isNotEmpty()) Text("Coming up: ${bills.joinToString(", ")}", Modifier.padding(horizontal = 22.dp, vertical = 6.dp), fontSize = 15.sp)
        if (dayItems.isEmpty() && bills.isEmpty()) Text(
            if (picked.isAfter(today)) "Nothing here yet." else "Nothing spent.", Modifier.padding(horizontal = 22.dp),
            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Gap(10)
        val dayName = when (picked) { today -> "today"; today.minusDays(1) -> "yesterday"; else -> dateChipLabel(picked, today) }
        OutlinedButton(onClick = { onAdd(picked) }, Modifier.padding(horizontal = 22.dp)) { Text("+ Add to $dayName") }
        BottomSpace()
    }
}

@Composable
private fun DayBox(d: CalendarDay, selected: Boolean, isToday: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(15.dp)
    val said = d.date.format(DAY_HEADER_FMT) + when {
        d.total > 0 -> ", ${money(d.total)}"
        d.noSpend -> ", nothing spent"
        else -> ""
    } + if (d.bills.isNotEmpty()) ", due: ${d.bills.joinToString()}" else ""
    val bg = when { d.heat > 0 -> cs.primary.copy(alpha = 0.16f + 0.76f * d.heat); d.noSpend -> LocalEmber.current.soft; else -> Color.Transparent }
    // the busiest days are nearly solid, so they take the ink that sits on the main color
    val ink = when { d.heat > 0.78f -> cs.onPrimary; d.heat > 0 || d.noSpend || isToday -> cs.onSurface; else -> cs.onSurfaceVariant }
    Column(
        modifier.height(54.dp).clip(shape).background(bg)
            .then(if (selected) Modifier.border(2.dp, cs.onSurface, shape) else Modifier)
            .clickable(onClick = onClick).semantics { contentDescription = said },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text("${d.date.dayOfMonth}", fontSize = 15.sp, maxLines = 1, color = ink,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold)
        when {
            d.total > 0 -> Text(tinyAmount(d.total), fontSize = 12.sp, maxLines = 1, softWrap = false, style = Tnum, color = ink)
            d.noSpend -> PathIcon(Icons24.CHECK, LocalEmber.current.good, 14.dp, 3f)
            d.bills.isNotEmpty() -> Box(Modifier.padding(top = 5.dp).size(6.dp).clip(CircleShape).background(cs.primary))
        }
    }
}
