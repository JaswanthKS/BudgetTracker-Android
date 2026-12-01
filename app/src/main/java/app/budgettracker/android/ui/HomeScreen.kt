package app.budgettracker.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.Goal
import app.budgettracker.android.data.Period
import app.budgettracker.android.data.inRange
import app.budgettracker.android.data.sumRange
import app.budgettracker.android.data.budgetStatus
import app.budgettracker.android.data.limitStatuses
import app.budgettracker.android.data.headlineFigures
import app.budgettracker.android.data.money
import app.budgettracker.android.data.moneyShort
import app.budgettracker.android.data.parseEntry
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: BudgetViewModel, notify: Notify) {
    val items by vm.items.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val syncError by vm.syncError.collectAsStateWithLifecycle()
    val income by vm.income.collectAsStateWithLifecycle()
    var showIncomeDialog by remember { mutableStateOf(false) }
    var goalToFund by remember { mutableStateOf<Goal?>(null) }
    val context = LocalContext.current
    val today = rememberToday()
    var text by rememberSaveable { mutableStateOf("") }
    // null = "today" (follows the clock); only set when you pick another date, cleared after Add
    var pickedDate by rememberSaveable { mutableStateOf<String?>(null) }
    val date = pickedDate?.let { LocalDate.parse(it) } ?: today
    val parsed = remember(text, settings) { parseEntry(text, settings.presets, settings.learn) }
    val good = remember(parsed) { parsed.filter { it.ok } }

    fun submit() {
        when {
            good.isEmpty() -> notify("Type something like “coffee 4.50”", null)
            good.size < parsed.size -> notify("Some items need an amount", null)
            else -> {
                val made = vm.add(parsed, date)
                text = ""; pickedDate = null
                notify("Added ${made.size} · ${money(made.sumOf { it.amount })}" + (vm.limitWarning(made)?.let { " · $it" } ?: "")) { vm.remove(made) }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Budget Tracker", fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
        syncError?.let { Text("Sync problem: $it", color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        Gap(12)

        // ---------- quick entry ----------
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp)) {
                Text("Add spending", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Gap(8)
                TextField(
                    value = text, onValueChange = { text = it },
                    placeholder = { Text("coffee 4.50, groceries 32") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    shape = RoundedCornerShape(10.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
                if (parsed.isNotEmpty()) {
                    Gap(8)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        parsed.forEach { p ->
                            Surface(shape = RoundedCornerShape(50), color = if (p.ok) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.error) {
                                if (p.ok) Row(Modifier.padding(horizontal = 10.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${p.name} · ", fontSize = 14.sp)
                                    CategoryPicker(p.category, { c ->
                                        vm.learn(p.name, c); notify("${p.name} is now always $c", null)
                                    }, MaterialTheme.colorScheme.primary)
                                    Text(" · ${money(p.amount)}", fontSize = 14.sp)
                                } else Text("“${p.raw}” needs an amount", Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onError)
                            }
                        }
                    }
                    if (good.size > 1) Text("Total ${money(good.sumOf { it.amount })}", Modifier.padding(top = 6.dp), fontWeight = FontWeight.SemiBold)
                }
                Gap(10)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { pickDate(context, date) { pickedDate = if (it == LocalDate.now()) null else it.toString() } },
                        contentPadding = PaddingValues(start = 14.dp, end = 16.dp),
                    ) {
                        Icon(Icons.Filled.DateRange, contentDescription = "Choose date", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(dateChipLabel(date, today))
                    }
                    Button(onClick = { submit() }, modifier = Modifier.weight(1f)) { Text("Add") }
                }
                Text(
                    if (date == today) "Tap the date to add spending for another day."
                    else "Adding to ${dateChipLabel(date, today)}. Tap the date to change it.",
                    Modifier.padding(top = 6.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Gap(12)
                Text("One tap", fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Gap(4)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    settings.presets.forEach { p ->
                        OutlinedButton(onClick = {
                            val made = vm.addPreset(p, date)
                            notify("Added ${p.name} · ${money(p.amount)}" + (vm.limitWarning(made)?.let { " · $it" } ?: "")) { vm.remove(made) }
                        }, colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Text("${p.name} ${money(p.amount)}")
                        }
                    }
                }
                Text(if (settings.presets.isEmpty()) "Add buttons for things you buy often (like a bus fare) in Settings." else "Change these in Settings. Typing just a button’s name uses its price.", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }

        Gap(20)
        if (items.isEmpty()) {
            Text("Nothing yet. Add your first expense above and your totals will appear here.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // ---------- headline numbers ----------
        val figs = remember(items, today) { headlineFigures(items, today) }
        figs.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { f ->
                    Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                        Text(f.label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(moneyShort(f.value), fontSize = 28.sp, fontWeight = FontWeight.Medium)
                        val d = f.value - f.previous
                        Text(
                            when {
                                f.value == 0.0 && f.previous == 0.0 -> "nothing yet"
                                f.previous < 0.005 -> "nothing spent ${f.versus}"
                                abs(d) < 0.005 -> "same as ${f.versus}"
                                d > 0 -> "▲ ${money(d)} more than ${f.versus}"
                                else -> "▼ ${money(-d)} less than ${f.versus}"
                            },
                            fontSize = 12.sp,
                            color = when {
                                f.previous < 0.005 -> MaterialTheme.colorScheme.onSurfaceVariant
                                d > 0.005 -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        // ---------- money in vs out this month ----------
        Gap(20)
        val monthStart = today.withDayOfMonth(1)
        val monthIncome = remember(income, today) { income.inRange(monthStart, today.plusDays(1)).sortedByDescending { it.date } }
        val inTotal = monthIncome.sumOf { it.amount }
        val outTotal = remember(items, today) { items.sumRange(monthStart, today.plusDays(1)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(today.month.getDisplayName(TextStyle.FULL, Locale.US) + " money", Modifier.weight(1f))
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
                        Text(moneyShort(v), fontSize = 22.sp, fontWeight = FontWeight.Medium,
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
                    Text("+" + money(e.amount), fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                    TextButton(onClick = {
                        vm.removeIncome(e)
                        notify("Removed ${e.name}") { vm.restoreIncome(e) }
                    }) { Text("✕") }
                }
            }
        }

        // ---------- savings goals ----------
        if (settings.goals.isNotEmpty()) {
            Gap(20)
            SectionTitle("Savings goals")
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
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Gap(6)
            }
        }

        // ---------- budget ----------
        Gap(16)
        val b = remember(items, settings.budget, today) { budgetStatus(items, settings.budget, today) }
        if (b == null) {
            Text("Set a monthly budget in Settings to see what you can safely spend each day.",
                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Monthly budget", Modifier.weight(1f))
                Text("${money(b.spent)} of ${money(b.budget)}", fontSize = 14.sp)
            }
            Gap(8)
            LinearProgressIndicator(
                progress = { (b.spent / b.budget).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(50)),
                color = if (b.left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
            Gap(8)
            Text(
                if (b.left >= 0) "${money(b.left)} left · about ${money(b.perDay)}/day for the next ${b.daysLeft} day${if (b.daysLeft > 1) "s" else ""}"
                else "${money(-b.left)} over budget this month",
                fontSize = 14.sp, fontWeight = FontWeight.Medium,
                color = if (b.left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text("At this pace the month ends near ${moneyShort(b.projected)}", fontSize = 13.sp,
                color = if (b.projected > b.budget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // ---------- category limits ----------
        val limits = remember(items, settings.limits, today) { limitStatuses(items, settings.limits, today) }
        if (limits.isNotEmpty()) {
            Gap(24)
            SectionTitle("Category limits")
            Gap(4)
            limits.forEach { l ->
                val color = when {
                    l.fraction > 1.0 -> MaterialTheme.colorScheme.error
                    l.fraction >= 0.8 -> LocalCaution.current
                    else -> MaterialTheme.colorScheme.primary
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(l.category, Modifier.weight(1f), fontSize = 14.sp)
                    Text(
                        if (l.spent > l.limit) "${money(l.spent - l.limit)} over" else "${money(l.limit - l.spent)} left",
                        fontSize = 13.sp, color = color, fontWeight = FontWeight.Medium,
                    )
                }
                Gap(4)
                LinearProgressIndicator(
                    progress = { l.fraction.toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                    color = color, trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    drawStopIndicator = {}, gapSize = 0.dp,
                )
                Text("${money(l.spent)} of ${money(l.limit)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // ---------- upcoming bills ----------
        if (settings.recurring.isNotEmpty()) {
            Gap(24)
            SectionTitle("Upcoming bills")
            Gap(4)
            val upcoming = remember(settings.recurring, today) { settings.recurring.map { it to it.nextDue() }.sortedBy { it.second } }
            upcoming.forEach { (r, due) ->
                val days = ChronoUnit.DAYS.between(today, due)
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.name)
                        Text(
                            when {
                                days <= 0L -> "due today"
                                days == 1L -> "due tomorrow"
                                else -> "due ${Period.DAY.longLabel(due)} · in $days days"
                            },
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(money(r.amount))
                }
            }
            val monthEnd = today.withDayOfMonth(today.lengthOfMonth())
            val stillToCome = upcoming.filter { !it.second.isAfter(monthEnd) }.sumOf { it.first.amount }
            if (stillToCome > 0) Text("Still to come this month: ${money(stillToCome)}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }

        Gap(24)
        Text("Today", fontWeight = FontWeight.SemiBold)
        val todays = remember(items, today) { items.filter { it.date == today.toString() }.sortedByDescending { it.createdAt } }
        if (todays.isEmpty()) Text("No spending today.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        todays.forEach { e ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(e.name, Modifier.weight(1f))
                Text(e.category, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
                Text(money(e.amount))
            }
        }
        Gap(24)
    }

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
