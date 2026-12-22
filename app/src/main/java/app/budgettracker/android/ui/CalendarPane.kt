package app.budgettracker.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.budgettracker.android.data.CalendarDay
import app.budgettracker.android.data.DAY_HEADER_FMT
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.Recurring
import app.budgettracker.android.data.calendarMonth
import app.budgettracker.android.data.money
import app.budgettracker.android.data.tinyAmount
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MONTH_TITLE = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

/** The month at a glance: darker days cost more, a tick means nothing was spent, a dot means a bill is coming. Tap a day to see it. */
@Composable
fun CalendarPane(
    items: List<Expense>, recurring: List<Recurring>, today: LocalDate,
    onAdd: (LocalDate) -> Unit, onEdit: (Expense) -> Unit,
) {
    var pickedText by rememberSaveable { mutableStateOf(today.toString()) }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val picked = LocalDate.parse(pickedText)
    val month = YearMonth.parse(monthText)
    val cal = remember(items, recurring, month, today) { calendarMonth(items, recurring, month, today) }
    fun go(to: YearMonth) {
        monthText = to.toString()
        // keep a day chosen that is on screen
        pickedText = (if (to == YearMonth.from(today)) today else to.atDay(1)).toString()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Gap(8)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { go(month.minusMonths(1)) }, Modifier.semantics { contentDescription = "Previous month" }) { Text("‹", fontSize = 22.sp) }
            Text(month.format(MONTH_TITLE), Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { go(month.plusMonths(1)) }, Modifier.semantics { contentDescription = "Next month" }) { Text("›", fontSize = 22.sp) }
            TextButton(onClick = { go(YearMonth.from(today)) }) { Text("Today") }
        }
        AppCard(padding = 12.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Bottom) {
                Text(money(cal.total), Modifier.weight(1f), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, style = Tnum, maxLines = 1)
                Text("${cal.noSpendDays} no-spend day${if (cal.noSpendDays == 1) "" else "s"}", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Gap(10)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Gap(4)
            val boxes: List<CalendarDay?> = List(cal.lead) { null } + cal.days
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                boxes.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        week.forEach { d ->
                            if (d == null) Spacer(Modifier.weight(1f))
                            else DayBox(d, d.date == picked, d.date == today, Modifier.weight(1f)) { pickedText = d.date.toString() }
                        }
                        repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        // ---------- the chosen day ----------
        val dayItems = remember(items, pickedText) { items.filter { it.date == pickedText }.sortedByDescending { it.createdAt } }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(picked.format(DAY_HEADER_FMT), Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (dayItems.isNotEmpty()) Text(money(dayItems.sumOf { it.amount }), fontSize = 16.sp, fontWeight = FontWeight.Bold, style = Tnum)
        }
        Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
            dayItems.forEachIndexed { i, e ->
                Box(Modifier.clip(groupShape(i, dayItems.size)).background(cardColor())) {
                    ExpenseRow(e, e.category + (if (e.paidWith.isNotBlank()) " · ${e.paidWith}" else "") + extrasText(e) +
                        (if (e.note.isNotBlank()) " · ${e.note}" else "")) { onEdit(e) }
                }
            }
        }
        val bills = cal.days.firstOrNull { it.date == picked }?.bills.orEmpty()
        if (bills.isNotEmpty()) Text("Coming up: ${bills.joinToString(", ")}", Modifier.padding(horizontal = 4.dp, vertical = 6.dp), fontSize = 14.sp)
        if (dayItems.isEmpty() && bills.isEmpty()) Text(
            if (picked.isAfter(today)) "Nothing here yet." else "Nothing spent.", Modifier.padding(horizontal = 4.dp),
            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Gap(10)
        val dayName = when (picked) { today -> "today"; today.minusDays(1) -> "yesterday"; else -> dateChipLabel(picked, today) }
        OutlinedButton(onClick = { onAdd(picked) }) { Text("+ Add to $dayName") }
        BottomSpace()
    }
}

@Composable
private fun DayBox(d: CalendarDay, selected: Boolean, isToday: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val said = d.date.format(DAY_HEADER_FMT) + when {
        d.total > 0 -> ", ${money(d.total)}"
        d.noSpend -> ", nothing spent"
        else -> ""
    } + if (d.bills.isNotEmpty()) ", due: ${d.bills.joinToString()}" else ""
    Column(
        modifier.aspectRatio(0.82f).clip(shape)
            .background(if (d.heat > 0) cs.primary.copy(alpha = 0.08f + 0.30f * d.heat) else cs.onSurface.copy(alpha = 0.03f))
            .then(if (selected) Modifier.border(2.dp, cs.primary, shape) else Modifier)
            .clickable(onClick = onClick).semantics { contentDescription = said }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("${d.date.dayOfMonth}", fontSize = 13.sp, maxLines = 1,
            fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Medium, color = if (isToday) cs.primary else cs.onSurface)
        when {
            d.total > 0 -> Text(tinyAmount(d.total), fontSize = 11.sp, maxLines = 1, softWrap = false, style = Tnum, color = cs.onSurface)
            d.noSpend -> PathIcon(Icons24.CHECK, cs.primary, 12.dp, 3f)
            d.bills.isNotEmpty() -> Box(Modifier.padding(bottom = 4.dp).size(6.dp).clip(CircleShape).background(cs.tertiary))
            else -> Spacer(Modifier.size(12.dp))
        }
    }
}
