package app.budgettracker.android.ui

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.BuildConfig
import app.budgettracker.android.data.Alerts
import app.budgettracker.android.data.Auth
import app.budgettracker.android.data.CATEGORY_COLORS
import app.budgettracker.android.data.Categories
import app.budgettracker.android.data.Cur
import app.budgettracker.android.data.CurrencyPref
import app.budgettracker.android.data.Feedback
import app.budgettracker.android.data.Goal
import app.budgettracker.android.data.MonthStart
import app.budgettracker.android.data.Period
import app.budgettracker.android.data.Preset
import app.budgettracker.android.data.Rates
import app.budgettracker.android.data.Reminder
import app.budgettracker.android.data.Report
import app.budgettracker.android.data.Weekly
import app.budgettracker.android.data.amountText
import app.budgettracker.android.data.budgetMonthOf
import app.budgettracker.android.data.convertAmount
import app.budgettracker.android.data.limitStatuses
import app.budgettracker.android.data.money
import app.budgettracker.android.data.moneyShort
import app.budgettracker.android.data.monthSpan
import app.budgettracker.android.data.monthStartOf
import app.budgettracker.android.data.moved
import app.budgettracker.android.data.rateText
import app.budgettracker.android.data.typedAmount
import app.budgettracker.android.data.sumRange
import app.budgettracker.android.widget.BudgetWidget
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

// The pages behind You, in the order they are listed there.

// ---------- your money ----------

@Composable
fun BudgetPage(vm: BudgetViewModel, notify: Notify, onBack: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val today = rememberToday()
    val span = monthSpan(today)
    val spent = remember(items, today, MonthStart.day) { items.sumRange(span.start, today.plusDays(1)) }
    val month = budgetMonthOf(today, settings.monthStart)
    val override = settings.monthBudgets[month.toString()] ?: 0.0
    val monthName = if (settings.monthStart == 1) month.month.getDisplayName(TextStyle.FULL, Locale.US) else "This month"
    var editing by remember { mutableStateOf(false) }
    var editingMonth by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val has = settings.budget > 0

    SubPage(
        "Monthly budget", "${moneyShort(spent)} spent so far", onBack,
        big = if (has) moneyShort(settings.budget) else "Not set",
        action = { HeroButton(Icons24.PEN, "Change the budget") { editing = true } },
    ) {
        SwitchRow("Carry over what’s left", "Adds what you don’t spend to next month", settings.rollover, { SettingIcon(Icons24.REPEAT, size = 44.dp) }) { vm.setRollover(it) }
        SettingRow("Month starts on", "Pick your payday to budget from one to the next", ordinal(settings.monthStart),
            lead = { SettingIcon(Icons24.CALENDAR, size = 44.dp) }) { picking = true }
        SettingRow("$monthName only", "A different budget, for a trip or a big month", if (override > 0) moneyShort(override) else "Off",
            lead = { SettingIcon(Icons24.STAR, size = 44.dp) }) { editingMonth = true }
        Gap(20)
        PageButton(if (has) "Change budget" else "Set a budget") { editing = true }
    }

    if (editing) OneAmountDialog(
        "Monthly budget", "Bills and everyday spending count toward it. Income and unaccounted spending don’t.", settings.budget, { editing = false },
        clearLabel = "Remove budget", onClear = {
            val before = settings.budget
            vm.setBudget(0.0); editing = false
            notify("Budget removed") { vm.setBudget(before) }
        },
    ) { vm.setBudget(it); editing = false; notify("Budget set to ${moneyShort(it)}", null) }

    if (editingMonth) OneAmountDialog(
        "Budget for ${Period.MONTH.longLabel(month.atDay(settings.monthStart))}", "Only for this month. After it, your usual budget is back.", override, { editingMonth = false },
        clearLabel = "Use the usual budget", onClear = { vm.setMonthBudget(month, 0.0); editingMonth = false; notify("Using your usual budget this month", null) },
    ) { vm.setMonthBudget(month, it); editingMonth = false; notify("Budget for this month set", null) }

    if (picking) AlertDialog(
        onDismissRequest = { picking = false },
        title = { Text("Month starts on") },
        text = {
            Column {
                Text("Totals, limits, Insights and Rewind follow it.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.padding(top = 8.dp).heightIn(max = 360.dp), state = rememberLazyListState((settings.monthStart - 3).coerceAtLeast(0))) {
                    items(MonthStart.MAX) { i ->
                        ChoiceRow(if (i == 0) "The 1st, like the calendar" else "The ${ordinal(i + 1)}", settings.monthStart == i + 1) {
                            vm.setMonthStart(i + 1); picking = false
                            notify("This month is now ${Period.MONTH.longLabel(monthStartOf(LocalDate.now()))}", null)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { picking = false }) { Text("Close") } },
    )
}

@Composable
fun LimitsPage(vm: BudgetViewModel, notify: Notify, onBack: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val today = rememberToday()
    val limits = remember(items, settings.limits, today, MonthStart.day) { limitStatuses(items, settings.limits, today) }
    val free = Categories.names.filter { it !in settings.limits }
    var editing by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }

    SubPage("Category limits", "You’re told at 80% and when you go over", onBack) {
        if (limits.isEmpty()) QuietNote("A limit is the most you want to spend on one category in a month, such as food. Insights shows how much is left.", Modifier.padding(bottom = 4.dp))
        limits.forEach { l ->
            LimitRow(l, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = "Change this limit") { editing = l.category }.padding(vertical = 9.dp))
        }
        Gap(18)
        if (free.isNotEmpty()) PageButton("Add a limit") { adding = true }
        if (limits.isNotEmpty()) QuietNote("Tap a limit to change or remove it.")
    }

    editing?.let { cat ->
        val before = settings.limits[cat] ?: 0.0
        OneAmountDialog(
            cat, "The most to spend in a month.", before, { editing = null },
            clearLabel = "Remove limit", onClear = { vm.setLimit(cat, 0.0); editing = null; notify("Limit removed for $cat") { vm.setLimit(cat, before) } },
        ) { vm.setLimit(cat, it); editing = null; notify("$cat limit set to ${money(it)}", null) }
    }
    if (adding) {
        var cat by remember { mutableStateOf(free.first()) }
        var text by remember { mutableStateOf("") }
        val amount = typedAmount(text)
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add a limit") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DropdownField(cat, free, { cat = free[it] }, Modifier.fillMaxWidth())
                    AmountField(text, { text = it }, label = "Most in a month", placeholder = "150")
                }
            },
            confirmButton = {
                TextButton(enabled = amount != null, onClick = {
                    vm.setLimit(cat, amount ?: 0.0); adding = false; notify("$cat limit set to ${money(amount ?: 0.0)}", null)
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun ButtonsPage(vm: BudgetViewModel, notify: Notify, onBack: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Preset?>(null) }

    SubPage("One-tap buttons", "They sit at the top of Home", onBack) {
        if (settings.presets.isEmpty()) QuietNote("Add something you buy often at the same price, such as a bus ride or a coffee. One tap on Home then adds it.", Modifier.padding(bottom = 4.dp))
        settings.presets.forEach { p ->
            SettingRow(p.name, value = money(p.amount), strong = true, lead = { CategoryTile(Categories.of(p.name, settings.learn), 44.dp) }) { editing = p }
        }
        Gap(18)
        PageButton("Add a button") { adding = true }
        if (settings.presets.isNotEmpty()) QuietNote("Tap one here to change, move or remove it. On Home, press and hold a button to keep that purchase out of your budget.")
    }

    if (adding) PresetDialog(null, settings.presets, { adding = false }, {}, {}) { new ->
        vm.setPresets(settings.presets + new); adding = false; notify("Added ${new.name}", null)
    }
    editing?.let { old ->
        PresetDialog(
            old, settings.presets, { editing = null },
            onMove = { up -> vm.setPresets(settings.presets.moved(old, up)) },
            onRemove = {
                val before = settings.presets
                vm.setPresets(before - old); editing = null
                notify("Removed “${old.name}” button") { vm.setPresets(before) }
            },
        ) { new ->
            vm.setPresets(settings.presets.map { if (it === old || it == old) new else it }); editing = null; notify("Saved ${new.name}", null)
        }
    }
}

/** Add a one-tap button, or change, move or remove [old]. */
@Composable
private fun PresetDialog(old: Preset?, all: List<Preset>, onDismiss: () -> Unit, onMove: (Boolean) -> Unit, onRemove: () -> Unit, onSave: (Preset) -> Unit) {
    var name by remember { mutableStateOf(old?.name.orEmpty()) }
    var text by remember { mutableStateOf(old?.let { amountText(it.amount) }.orEmpty()) }
    val amount = typedAmount(text)
    val at = all.indexOf(old)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (old == null) "Add a button" else "Change button") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name") }, placeholder = { Text("e.g. Coffee") })
                AmountField(text, { text = it }, label = "Price")
                if (old != null) Column {
                    DialogAction("Move up", enabled = at > 0) { onMove(true) }
                    DialogAction("Move down", enabled = at in 0 until all.lastIndex) { onMove(false) }
                    DialogAction("Remove button", danger = true, onClick = onRemove)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && amount != null, onClick = { amount?.let { onSave(Preset(name.trim(), it)) } }) { Text(if (old == null) "Add" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun GoalsPage(vm: BudgetViewModel, notify: Notify, onBack: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    var adding by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<Goal?>(null) }

    SubPage("Savings goals", "Things you’re putting money aside for", onBack) {
        if (settings.goals.isEmpty()) QuietNote("Add a trip, a phone or an emergency fund, and put money toward it when you can. It doesn’t count as spending.", Modifier.padding(bottom = 4.dp))
        settings.goals.forEach { g ->
            val frac = (g.saved / g.target).coerceIn(0.0, 1.0)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = "Open this goal") { opened = g }.padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                TintTile(Icons24.STAR, Tint.purple, 46.dp)
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(g.name, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("${(frac * 100).roundToInt()}%", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = quiet)
                    }
                    FillBar(frac.toFloat(), LocalEmber.current.good, Modifier.padding(vertical = 7.dp))
                    Text("${money(g.saved)} of ${money(g.target)}", fontSize = 13.sp, color = quiet, style = Tnum)
                }
            }
        }
        Gap(18)
        PageButton("Add a goal") { adding = true }
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        var text by remember { mutableStateOf("") }
        val amount = typedAmount(text)
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add a goal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("What for?") }, placeholder = { Text("e.g. Emergency fund") })
                    AmountField(text, { text = it }, label = "How much", placeholder = "3000")
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && amount != null, onClick = {
                    vm.addGoal(name, amount ?: 0.0); adding = false; notify("${name.trim()} goal added", null)
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
    opened?.let { g ->
        var text by remember(g.id) { mutableStateOf("") }
        var removing by remember(g.id) { mutableStateOf(false) }
        val amount = typedAmount(text)
        if (removing) ConfirmDialog(
            "Remove ${g.name}?", "This removes the goal and the ${money(g.saved)} you noted for it. Your spending isn’t affected.", "Remove", { opened = null },
        ) { vm.removeGoal(g.id); opened = null; notify("${g.name} removed", null) }
        else AlertDialog(
            onDismissRequest = { opened = null },
            title = { Text(g.name) },
            text = {
                Column {
                    AmountField(text, { text = it }, label = "Add money")
                    QuietNote("${money(g.saved)} of ${money(g.target)} so far.")
                    DialogAction("Remove goal", danger = true) { removing = true }
                }
            },
            confirmButton = {
                TextButton(enabled = amount != null, onClick = {
                    val a = amount ?: 0.0
                    vm.addToGoal(g.id, a); opened = null
                    notify("Added ${money(a)} to ${g.name}") { vm.addToGoal(g.id, -a) }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { opened = null }) { Text("Cancel") } },
        )
    }
}

// ---------- set up ----------

@Composable
fun CategoriesPage(vm: BudgetViewModel, notify: Notify, onBack: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<String?>(null) }

    SubPage("Categories", "${Categories.names.size} in use, ${settings.customCategories.size} of them yours", onBack) {
        SettingsHeader("Your own", first = true)
        if (settings.customCategories.isEmpty()) QuietNote("Add one for anything the built-in categories miss.", Modifier.padding(bottom = 4.dp))
        settings.customCategories.forEach { c ->
            SettingRow(c.name, lead = { CategoryTile(c.name, 44.dp) }) { removing = c.name }
        }
        Gap(14)
        PageButton("Add a category") { adding = true }

        SettingsHeader("Remembered for you")
        if (settings.learn.isEmpty()) QuietNote("Change an item’s category anywhere and it’s remembered here for next time.")
        settings.learn.entries.sortedBy { it.key }.forEach { (name, cat) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CategoryTile(cat, 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(cat, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { vm.forget(name) }) { Text("Forget") }
            }
        }
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        var color by remember { mutableStateOf(CATEGORY_COLORS[settings.customCategories.size % CATEGORY_COLORS.size]) }
        var problem by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add a category") },
            text = {
                Column {
                    OutlinedTextField(
                        name, { name = it.take(24); problem = null }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name") },
                        isError = problem != null, supportingText = problem?.let { { Text(it) } },
                    )
                    ColorChoices(CATEGORY_COLORS, color) { color = it }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    problem = vm.addCustomCategory(name, color)
                    if (problem == null) { adding = false; notify("Added ${name.trim()}", null) }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
    removing?.let { c ->
        ConfirmDialog("Remove $c?", "Entries in it move to Other. This can’t be undone.", "Remove", { removing = null }) {
            vm.removeCustomCategory(c); removing = null; notify("Removed $c. Its entries moved to Other", null)
        }
    }
}

@Composable
fun CurrencyPage(vm: BudgetViewModel, notify: Notify, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    SubPage("Currency", "How amounts are shown", onBack) {
        Cur.entries.forEach { c ->
            ChoiceRow(c.label, c == CurrencyPref.current, c.code, lead = {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(35)).background(cardColor()), contentAlignment = Alignment.Center) {
                    Text(c.symbol, fontSize = if (c.symbol.length > 2) 13.sp else 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }) {
                vm.setCurrency(c.code)
                scope.launch { runCatching { BudgetWidget().updateAll(context) } }
                notify("Currency set to ${c.code}", null)
            }
        }
        QuietNote("Amounts you’ve already added keep their numbers. They aren’t converted.")
    }
}

@Composable
fun ConverterPage(onBack: () -> Unit) {
    val context = LocalContext.current
    // start from the currency the person uses, converting into rupees (or dollars, for someone already in rupees)
    var fromCode by rememberSaveable { mutableStateOf(CurrencyPref.current.code) }
    var toCode by rememberSaveable { mutableStateOf(if (CurrencyPref.current == Cur.USD) "INR" else "USD") }
    var amountText by rememberSaveable { mutableStateOf("100") }
    var quote by remember { mutableStateOf<Rates.Quote?>(null) }
    var loading by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    LaunchedEffect(fromCode, toCode, refresh) {
        loading = true
        quote = Rates.get(context, fromCode, toCode)
        loading = false
    }
    val names = Cur.entries.map { "${it.code}, ${it.label}" }
    val q = quote
    val amount = typedAmount(amountText)
    val target = Cur.entries.first { it.code == toCode }
    val result = if (q != null && amount != null) target.format(convertAmount(amount, q.rate)) else "–"
    val line = when {
        q != null -> "1 $fromCode = ${rateText(q.rate)} $toCode"
        loading -> "Getting the latest rate…"
        else -> "No rate yet"
    }

    SubPage("Currency converter", line, onBack, big = result) {
        Gap(4)
        OutlinedTextField(
            amountText, { amountText = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Amount") },
            prefix = { Text(Cur.entries.first { it.code == fromCode }.symbol) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        Gap(12)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DropdownField(fromCode, names, { fromCode = Cur.entries[it].code }, Modifier.weight(1f))
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(18.dp)).background(cardColor())
                    .clickable(onClickLabel = "Swap the currencies") { val t = fromCode; fromCode = toCode; toCode = t },
                contentAlignment = Alignment.Center,
            ) { PathIcon(Icons24.SWAP, MaterialTheme.colorScheme.primary, 22.dp, 2f) }
            DropdownField(toCode, names, { toCode = Cur.entries[it].code }, Modifier.weight(1f))
        }
        Gap(16)
        PageButton(if (loading) "Updating…" else "Refresh rate", main = false, enabled = !loading) { refresh++ }
        if (q != null) {
            val day = runCatching { Period.DAY.longLabel(LocalDate.parse(q.date)) }.getOrDefault(q.date)
            if (q.fresh) QuietNote("Daily rate, published $day. Banks and transfer services set their own rate and fees, so what arrives will differ a little.")
            else Text("Saved rate from $day. No connection, so it may be out of date.", Modifier.padding(top = 14.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.error)
        } else if (!loading) Text("Couldn’t get a rate. Check your connection and try again.", Modifier.padding(top = 14.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.error)
        QuietNote("Only the two currency codes are sent to get a rate.")
    }
}

// ---------- the app ----------

/** How many alerts are on, for the list on You. */
fun alertsOn(): Int = listOf(Reminder.enabled, Alerts.bills, Alerts.limits, Weekly.enabled).count { it }

private fun setAlert(context: Context, kind: String, on: Boolean) = when (kind) {
    "reminder" -> Reminder.set(context, enabled = on)
    "bills" -> Alerts.setBills(context, on)
    "limits" -> Alerts.setLimits(context, on)
    else -> Weekly.set(context, on)
}

@Composable
fun AlertsPage(notify: Notify, onBack: () -> Unit) {
    val context = LocalContext.current
    // the switch that is waiting for the permission question
    var waiting by rememberSaveable { mutableStateOf("") }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok && waiting.isNotEmpty()) setAlert(context, waiting, true)
        else if (!ok) notify("Notifications are turned off for Budget Tracker in your phone's settings", null)
        waiting = ""
    }
    fun flip(kind: String, on: Boolean) {
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (on && needsPermission) { waiting = kind; ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
        else setAlert(context, kind, on)
    }
    val at = LocalTime.of(Reminder.hour, Reminder.minute).format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
    val n = alertsOn()

    SubPage("Alerts", if (n == 0) "All off" else "$n of 4 are on", onBack) {
        SwitchRow("Daily reminder", "$at, if nothing is logged", Reminder.enabled, { TintTile(Icons24.BELL, Tint.orange) },
            // once it's on, tapping the row changes the time
            onOpen = if (Reminder.enabled) ({
                TimePickerDialog(context, { _, h, m -> Reminder.set(context, hour = h, minute = m) }, Reminder.hour, Reminder.minute, false).show()
            }) else null) { flip("reminder", it) }
        SwitchRow("Bills", "The morning before one is due, and on the day", Alerts.bills, { TintTile(Icons24.RECEIPT, Tint.gold) }) { flip("bills", it) }
        SwitchRow("Limits", "When a category reaches 80%, and when it runs out", Alerts.limits, { TintTile(Icons24.TARGET, Tint.green) }) { flip("limits", it) }
        SwitchRow("Weekly summary", "Sunday at 6 PM", Weekly.enabled, { TintTile(Icons24.WEEK, Tint.blue) }) { flip("weekly", it) }
        if (Reminder.enabled) QuietNote("Tap the daily reminder to change its time.")
    }
}

@Composable
fun DataPage(vm: BudgetViewModel, notify: Notify, onBack: () -> Unit) {
    val context = LocalContext.current
    val local by vm.local.collectAsStateWithLifecycle()
    fun writeTo(uri: Uri, body: String, what: String) {
        runCatching {
            val out = context.contentResolver.openOutputStream(uri) ?: error("no stream")
            out.use { it.write(body.toByteArray()) }
        }.onSuccess { notify("$what saved", null) }.onFailure { notify("Couldn't save the $what", null) }
    }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) writeTo(uri, vm.exportBackup(), "Backup")
    }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) writeTo(uri, vm.exportCsv(), "CSV file")
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            val n = if (text == null) -1 else vm.importBackup(text)
            notify(if (n < 0) "That file isn't a budget backup" else "Restored $n entr${if (n == 1) "y" else "ies"}", null)
        }
    }

    SubPage("Data and backup", if (local) "Kept on this phone only" else "Saved to your account", onBack) {
        SettingsHeader("Backup", first = true)
        SettingRow("Download a backup", "Your entries and settings in one file", lead = { TintTile(Icons24.DOWNLOAD, Tint.green) }) {
            saveBackup.launch("budget-backup-${LocalDate.now()}.json")
        }
        SettingRow("Restore a backup", "Adds what’s missing and keeps the rest", lead = { TintTile(Icons24.UPLOAD, Tint.blue) }) {
            restore.launch(arrayOf("application/json", "*/*"))
        }
        SettingsHeader("Spreadsheets")
        SettingRow("Save as CSV", "Opens in Excel or Google Sheets", lead = { TintTile(Icons24.GRID, Tint.purple) }) { saveCsv.launch("budget-${LocalDate.now()}.csv") }
        CsvImportRow(vm, notify)
        QuietNote(
            if (local) "If this phone is lost, so is your budget. Download a backup now and then, or sign in to have it saved for you."
            else "Your budget syncs to every phone you sign in on, and works offline. A backup file is extra insurance.",
        )
    }
}

@Composable
fun HelpPage(vm: BudgetViewModel, notify: Notify, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by vm.user.collectAsStateWithLifecycle()
    val local by vm.local.collectAsStateWithLifecycle()
    var writing by remember { mutableStateOf(false) }
    SubPage("Help and feedback", "Every note is read", onBack) {
        // the in-app form needs an account to send from
        if (!local) SettingRow("Send feedback", "A problem or an idea", lead = { TintTile(Icons24.HELP, Tint.orange) }) { writing = true }
        SettingRow(if (local) "Email the developer" else "Email instead", "Opens your email app", lead = { TintTile(Icons24.MAIL, Tint.blue) }) { sendFeedback(context) }
        SettingRow("Privacy policy", "What is stored, and how to delete it", lead = { TintTile(Icons24.SHIELD, Tint.green) }) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://apps.spacecuriosity.com/budget-tracker/privacy/"))) }
                .onFailure { notify("No browser found on this phone", null) }
        }
        QuietNote("Budget Tracker ${BuildConfig.VERSION_NAME}")
    }
    if (writing) FeedbackDialog(
        email = user?.email,
        onDismiss = { writing = false },
        onSend = { type, message, details, reply ->
            writing = false
            val uid = user?.uid
            val mail = user?.email
            val task = Feedback.send(type, message, details, if (reply && uid != null && mail != null) uid to mail else null)
            scope.launch {
                // offline writes are kept by the phone and sent later, so don't wait forever
                when (withTimeoutOrNull(8000) { runCatching { task.await() }.isSuccess }) {
                    true -> notify("Thanks! Your feedback was sent", null)
                    false -> notify("Couldn't send your feedback. Please try again or use Email instead", null)
                    null -> notify("Saved. It will be sent when you're back online", null)
                }
            }
        },
    )
}

@Composable
fun ProfilePage(vm: BudgetViewModel, notify: Notify, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as Activity
    val scope = rememberCoroutineScope()
    val user by vm.user.collectAsStateWithLifecycle()
    val local by vm.local.collectAsStateWithLifecycle()
    val shown = ProfilePrefs.name.ifBlank { user?.displayName?.substringBefore(' ').orEmpty() }
    var name by remember { mutableStateOf(shown) }
    var confirmDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    SubPage("Profile", if (local) "On this phone only" else user?.email.orEmpty(), onBack) {
        SettingsHeader("Name", first = true)
        OutlinedTextField(
            name, { name = it.take(30) }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Your name") },
            supportingText = { Text("Shown at the top of You. Kept on this phone.") },
            trailingIcon = if (name.trim() != shown) ({ TextButton(onClick = { ProfilePrefs.set(context, name); notify("Name saved", null) }) { Text("Save") } }) else null,
        )
        SettingsHeader("Account")
        if (local) {
            QuietNote("Your budget is only on this phone. If the phone is lost or the app is removed, it’s gone unless you have a backup.")
            QuietNote("Sign in with Google to save it, use it on other phones and attach receipts. Everything you’ve added comes along.")
            error?.let { Text(it, Modifier.padding(top = 10.dp), fontSize = 14.sp, color = MaterialTheme.colorScheme.error) }
            Gap(16)
            PageButton(if (busy) "Signing in…" else "Sign in with Google", enabled = !busy) {
                busy = true; error = null
                scope.launch {
                    Auth.signIn(activity).onFailure {
                        if (Auth.cancelled(it)) return@onFailure
                        Report.problem("sign in", it)
                        val (msg, code) = Auth.describeFailure(it)
                        error = "$msg (code: $code)"
                    }
                    busy = false
                }
            }
        } else {
            Gap(4)
            PageButton("Sign out", main = false) { scope.launch { Auth.signOut(activity) } }
        }
        Gap(8)
        DialogAction(if (local) "Delete everything on this phone" else if (busy) "Deleting…" else "Delete account", danger = true, enabled = !busy) { confirmDelete = true }
    }

    if (confirmDelete && local) ConfirmDialog(
        "Delete everything?",
        "This permanently deletes all your entries, budget, bills and settings kept in the app on this phone. There is no other copy unless you downloaded a backup.",
        "Delete", { confirmDelete = false },
    ) { confirmDelete = false; vm.deleteLocal() }
    else if (confirmDelete) ConfirmDialog(
        "Delete your account?",
        "This permanently deletes all your entries, budget, buttons, learned categories and receipts from every phone, and removes your account. Download a backup first if you might want your data. Google will ask you to confirm your account.",
        "Delete", { confirmDelete = false },
    ) {
        confirmDelete = false; busy = true
        vm.deleteAccount(activity) {
            busy = false
            notify("Account not deleted. Check your connection and try again.", null)
        }
    }
}

/**
 * Opens the phone's email app with the app version and phone details filled in.
 * Nothing is sent until the person presses Send, and they can edit or remove any of it.
 */
private fun sendFeedback(context: Context) {
    val body = """
        |What happened (or what you'd like):
        |
        |
        |---
        |App ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})
        |Phone: ${Build.MANUFACTURER} ${Build.MODEL}
        |Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})
    """.trimMargin()
    // Subject and body go inside the mailto link itself: Gmail ignores them when they are sent as separate extras.
    val uri = Uri.parse("mailto:contact@spacecuriosity.com?subject=${Uri.encode("Budget Tracker feedback")}&body=${Uri.encode(body)}")
    runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, uri)) }.onFailure {
        android.widget.Toast.makeText(context, "No email app found. Write to contact@spacecuriosity.com", android.widget.Toast.LENGTH_LONG).show()
    }
}
