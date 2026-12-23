package app.budgettracker.android.ui

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.imePadding
import kotlinx.coroutines.tasks.await
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.RoundedCornerShape
import app.budgettracker.android.data.Alerts
import app.budgettracker.android.data.Reminder
import app.budgettracker.android.data.Weekly
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import app.budgettracker.android.data.Cur
import app.budgettracker.android.data.CurrencyPref
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.glance.appwidget.updateAll
import app.budgettracker.android.widget.BudgetWidget
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import android.app.Activity
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.rememberCoroutineScope
import app.budgettracker.android.data.Auth
import kotlinx.coroutines.launch
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.Categories
import app.budgettracker.android.data.MonthStart
import app.budgettracker.android.data.Period
import app.budgettracker.android.data.budgetMonthOf
import app.budgettracker.android.data.monthStartOf
import app.budgettracker.android.BuildConfig
import app.budgettracker.android.data.Preset
import app.budgettracker.android.data.Rates
import app.budgettracker.android.data.convertAmount
import app.budgettracker.android.data.rateText
import app.budgettracker.android.data.money
import app.budgettracker.android.data.moneyShort
import app.budgettracker.android.data.round2
import java.time.LocalDate

/** 1 -> "1st", 22 -> "22nd", 13 -> "13th". */
internal fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "$n$suffix"
}

/** A dropdown that looks like a text field, so it lines up with the fields beside it. */
@Composable
internal fun DropdownField(text: String, options: List<String>, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = MaterialTheme.shapes.extraSmall,
            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        ) {
            Text(text, Modifier.weight(1f), maxLines = 1)
            Text("▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onPick(i) }) }
        }
    }
}

private class PresetRow(name: String, amount: String) {
    var name by mutableStateOf(name)
    var amount by mutableStateOf(amount)
}

@Composable
fun SettingsScreen(vm: BudgetViewModel, notify: Notify, startPage: String = "main", onStartPageUsed: () -> Unit = {}) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val user by vm.user.collectAsStateWithLifecycle()
    val local by vm.local.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ---------- backup / restore through the phone's file picker ----------
    fun writeTo(uri: android.net.Uri, body: String, what: String) {
        runCatching {
            val out = context.contentResolver.openOutputStream(uri) ?: error("no stream")
            out.use { it.write(body.toByteArray()) }
        }.onSuccess { notify("$what saved", null) }.onFailure { notify("Couldn't save the $what", null) }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) writeTo(uri, vm.exportBackup(), "Backup")
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) writeTo(uri, vm.exportCsv(), "CSV file")
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            val n = if (text == null) -1 else vm.importBackup(text)
            notify(if (n < 0) "That file isn't a budget backup" else "Restored $n entr${if (n == 1) "y" else "ies"}", null)
        }
    }

    var page by rememberSaveable { mutableStateOf(startPage) }
    // the shortcut is used once; the next visit to Settings starts at the list again
    androidx.compose.runtime.LaunchedEffect(Unit) { onStartPageUsed() }
    androidx.activity.compose.BackHandler(enabled = page != "main") { page = "main" }
    val activity = context as Activity
    fun refreshWidget() { scope.launch { runCatching { BudgetWidget().updateAll(context) } } }

    androidx.compose.animation.AnimatedContent(
        targetState = page,
        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(90)) },
        label = "settings page",
    ) { pg ->
    when (pg) {
        "budget" -> SubPage("Budget and buttons", { page = "main" }) {
            AppCard {
        // ---------- budget ----------
        SectionTitle("Monthly budget")
        var budgetText by remember(settings.budget) { mutableStateOf(if (settings.budget > 0) "%.0f".format(settings.budget) else "") }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                budgetText, { budgetText = it }, Modifier.weight(1f), singleLine = true,
                prefix = { Text(CurrencyPref.current.symbol) }, placeholder = { Text("e.g. 800") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Button(onClick = {
                val v = budgetText.toDoubleOrNull() ?: 0.0
                vm.setBudget(v); notify(if (v > 0) "Budget set" else "Budget removed", null)
            }) { Text("Save") }
        }
        Gap(12)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Carry over what's left", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text("Budget you don't spend is added to next month's budget.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.material3.Switch(checked = settings.rollover, onCheckedChange = { vm.setRollover(it) })
        }
        Gap(12)
        Text("Month starts on", fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text("Choose your payday to budget from one pay to the next. Totals, limits, Insights and Rewind follow it.", fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Gap(6)
        DropdownField(
            if (settings.monthStart == 1) "The 1st (calendar month)" else "The ${ordinal(settings.monthStart)}",
            (1..MonthStart.MAX).map { if (it == 1) "The 1st (calendar month)" else "The ${ordinal(it)}" },
            { i ->
                vm.setMonthStart(i + 1)
                notify("This month is now ${Period.MONTH.longLabel(monthStartOf(LocalDate.now()))}", null)
            },
        )
        Gap(12)
        val thisMonth = budgetMonthOf(LocalDate.now(), settings.monthStart)
        var monthText by remember(settings.monthBudgets, thisMonth) {
            mutableStateOf(settings.monthBudgets[thisMonth.toString()]?.let { "%.0f".format(it) } ?: "")
        }
        Text("Just for ${Period.MONTH.longLabel(thisMonth.atDay(settings.monthStart))}", fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text("A different budget for this month only, such as a trip month. Leave it empty to use your usual budget.", fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Gap(6)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                monthText, { monthText = it }, Modifier.weight(1f), singleLine = true,
                prefix = { Text(CurrencyPref.current.symbol) }, placeholder = { Text(if (settings.budget > 0) "%.0f".format(settings.budget) else "e.g. 1200") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Button(onClick = {
                val v = monthText.toDoubleOrNull() ?: 0.0
                vm.setMonthBudget(thisMonth, v)
                notify(if (v > 0) "Budget for this month set" else "Using your usual budget this month", null)
            }) { Text("Set") }
        }

            }
            Gap(12)
            AppCard {
        // ---------- one-tap buttons ----------
        SectionTitle("One-tap buttons")
        Text("Fixed-price items. On Home, tap one to add it, or press and hold to keep it out of your budget. You can also type just the name.", fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Gap(8)
        val rows = remember { mutableStateListOf<PresetRow>() }
        LaunchedEffect(settings.presets) {
            rows.clear(); rows.addAll(settings.presets.map { PresetRow(it.name, fmt2(it.amount)) })
        }
        fun validRows() = rows.mapNotNull { r ->
            val a = r.amount.toDoubleOrNull()
            if (r.name.isBlank() || a == null || a <= 0) null else Preset(r.name.trim(), round2(a))
        }
        val newRowFocus = remember { androidx.compose.ui.focus.FocusRequester() }
        var focusRow by remember { mutableStateOf(-1) }
        var focusTick by remember { mutableStateOf(0) }
        LaunchedEffect(focusTick) { if (focusTick > 0) runCatching { newRowFocus.requestFocus() } }
        rows.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    r.name, { r.name = it },
                    Modifier.weight(1f).then(if (i == focusRow) Modifier.focusRequester(newRowFocus) else Modifier),
                    singleLine = true, placeholder = { Text("Name") },
                )
                OutlinedTextField(
                    r.amount, { r.amount = it }, Modifier.width(96.dp).padding(start = 6.dp), singleLine = true,
                    prefix = { Text(CurrencyPref.current.symbol) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                // removing a button saves right away (with Undo), so it can't come back after switching tabs.
                // Only the button goes; entries already added with it stay.
                TextButton(onClick = {
                    val before = settings.presets
                    val gone = r.name.trim()
                    rows.removeAt(i)
                    val after = validRows()
                    if (after != before) {
                        vm.setPresets(after)
                        notify(if (gone.isEmpty()) "Button removed" else "Removed “$gone” button") { vm.setPresets(before) }
                    }
                }) { Text("✕") }
            }
        }
        val unsaved = validRows() != settings.presets
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { rows.add(PresetRow("", "")); focusRow = rows.lastIndex; focusTick++ }) { Text("+ Add button") }
            Button(onClick = { vm.setPresets(validRows()); notify("Buttons saved", null) }, enabled = unsaved) {
                Text(if (unsaved) "Save buttons" else "Saved")
            }
        }

            }
            Gap(12)
            AppCard {
        // ---------- savings goals ----------
        SectionTitle("Savings goals")
        Text("Something you're saving toward. Add money to it from Insights.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Gap(8)
        settings.goals.forEach { g ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(g.name)
                    Text("${money(g.saved)} of ${money(g.target)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { vm.removeGoal(g.id); notify("${g.name} removed", null) }) { Text("Remove") }
            }
        }
        var goalName by remember { mutableStateOf("") }
        var goalTarget by remember { mutableStateOf("") }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(goalName, { goalName = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("e.g. Emergency fund") })
            OutlinedTextField(
                goalTarget, { goalTarget = it }, Modifier.width(120.dp).padding(start = 6.dp), singleLine = true,
                prefix = { Text(CurrencyPref.current.symbol) }, placeholder = { Text("3000") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
        val goalAmt = goalTarget.toDoubleOrNull()
        Button(
            onClick = {
                vm.addGoal(goalName, round2(goalAmt ?: 0.0))
                notify("${goalName.trim()} goal added", null)
                goalName = ""; goalTarget = ""
            },
            enabled = goalName.isNotBlank() && goalAmt != null && goalAmt > 0,
        ) { Text("Add goal") }

            }
            Gap(12)
            AppCard {
        // ---------- category limits ----------
        SectionTitle("Category limits")
        Text("A monthly cap for a category. Insights shows how much is left, and you're warned at 80% and when you go over.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Gap(8)
        var limitCat by remember { mutableStateOf(Categories.names.first()) }
        var limitAmount by remember { mutableStateOf("") }
        if (settings.limits.isNotEmpty())
            Text("Tap a limit to change it.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        settings.limits.entries.sortedBy { it.key }.forEach { (cat, lim) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                    limitCat = cat
                    limitAmount = if (lim % 1.0 == 0.0) lim.toLong().toString() else lim.toString()
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(cat, Modifier.weight(1f))
                Text("${money(lim)}/month", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { vm.setLimit(cat, 0.0); notify("Limit removed for $cat", null) }) { Text("Remove") }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            DropdownField(limitCat, Categories.names, { limitCat = Categories.names[it] }, Modifier.weight(1f))
            OutlinedTextField(
                limitAmount, { limitAmount = it }, Modifier.weight(1f), singleLine = true,
                prefix = { Text(CurrencyPref.current.symbol) }, placeholder = { Text("150") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
        Gap(8)
        val limitAmt = limitAmount.toDoubleOrNull()
        Button(
            onClick = {
                vm.setLimit(limitCat, round2(limitAmt ?: 0.0))
                notify("$limitCat limit set to ${money(round2(limitAmt ?: 0.0))}/month", null)
                limitAmount = ""
            },
            enabled = limitAmt != null && limitAmt > 0,
        ) { Text(if (limitCat in settings.limits) "Update limit" else "Set limit") }

            }
            Gap(12)
        }
        "bills" -> SubPage("Bills and subscriptions", { page = "main" }) { BillsPage(vm, notify) }
        "converter" -> SubPage("Currency converter", { page = "main" }) {
            AppCard {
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
                val names = Cur.entries.map { "${it.code} · ${it.label}" }
                Text("Amount", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    amountText, { amountText = it }, Modifier.fillMaxWidth(), singleLine = true,
                    prefix = { Text(Cur.entries.first { it.code == fromCode }.symbol) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Gap(10)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DropdownField(fromCode, names, { fromCode = Cur.entries[it].code }, Modifier.weight(1f))
                    TextButton(onClick = { val t = fromCode; fromCode = toCode; toCode = t }) { Text("⇄") }
                    DropdownField(toCode, names, { toCode = Cur.entries[it].code }, Modifier.weight(1f))
                }
                Gap(16)
                val q = quote
                val amt = amountText.toDoubleOrNull()
                val target = Cur.entries.first { it.code == toCode }
                if (q != null && amt != null && amt >= 0) {
                    Text(target.format(convertAmount(amt, q.rate)), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("1 $fromCode = ${rateText(q.rate)} $toCode", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val day = runCatching { Period.DAY.longLabel(java.time.LocalDate.parse(q.date)) }.getOrDefault(q.date)
                    Text(
                        if (q.fresh) "Daily rate, published $day" else "Saved rate from $day. No connection, so it may be out of date.",
                        fontSize = 12.sp, color = if (q.fresh) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                } else if (loading) {
                    Text("Getting the latest rate…", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (q == null) {
                    Text("Couldn't get a rate. Check your connection and try again.", fontSize = 14.sp, color = MaterialTheme.colorScheme.error)
                } else {
                    Text("Enter an amount", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Gap(8)
                OutlinedButton(onClick = { refresh++ }, enabled = !loading) { Text(if (loading) "Updating…" else "Refresh rate") }
            }
            Gap(12)
            AppCard {
                Text("Rates are daily reference rates, so they won't match a live market tick. Banks and money-transfer services use their own rate and fees, so the amount that arrives will differ a little.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Gap(6)
                Text("Only the two currency codes are sent to get a rate. Your spending stays on your account.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        "categories" -> SubPage("Categories", { page = "main" }) {
            AppCard {
                SectionTitle("Your own categories")
                Text("Add one for things the built-in categories miss. It shows up in filters, charts, limits and when you edit an entry.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Gap(8)
                settings.customCategories.forEach { c ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        CategoryTile(c.name, 32.dp)
                        Text(c.name, Modifier.weight(1f).padding(start = 12.dp))
                        TextButton(onClick = { vm.removeCustomCategory(c.name); notify("Removed ${c.name}. Its entries moved to Other", null) }) { Text("Remove") }
                    }
                }
                var newCatName by remember { mutableStateOf("") }
                var newCatColor by remember { mutableStateOf(app.budgettracker.android.data.CATEGORY_COLORS.first()) }
                OutlinedTextField(
                    newCatName, { newCatName = it.take(24) }, Modifier.fillMaxWidth().padding(top = 4.dp), singleLine = true,
                    label = { Text("Category name") }, shape = RoundedCornerShape(14.dp),
                )
                Gap(10)
                app.budgettracker.android.data.CATEGORY_COLORS.chunked(5).forEach { rowColors ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowColors.forEach { col ->
                            Box(
                                Modifier.size(32.dp).clip(CircleShape).background(Color(col.toInt())).clickable { newCatColor = col }
                                    .then(if (col == newCatColor) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        val err = vm.addCustomCategory(newCatName, newCatColor)
                        if (err != null) notify(err, null) else { notify("Added ${newCatName.trim()}", null); newCatName = "" }
                    },
                    enabled = newCatName.isNotBlank(),
                ) { Text("Add category") }
            }
            Gap(12)
            AppCard {
        // ---------- learned categories ----------
        SectionTitle("Categories you've taught it")
        if (settings.learn.isEmpty()) Text("None yet. Change an item's category anywhere and it's remembered here.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        settings.learn.entries.sortedBy { it.key }.forEach { (name, cat) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f))
                Text(cat, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { vm.forget(name) }) { Text("Forget") }
            }
        }

            }
            Gap(12)
        }
        "payments" -> SubPage("Payment methods", { page = "main" }) { PaymentMethodsPage(vm, notify) }
        "currency" -> SubPage("Currency and region", { page = "main" }) {
            AppCard {
        // ---------- currency ----------
        SectionTitle("Currency")
        var currencyMenu by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { currencyMenu = true }) {
                Text("${CurrencyPref.current.symbol}  ${CurrencyPref.current.label} (${CurrencyPref.current.code}) ▾")
            }
            DropdownMenu(expanded = currencyMenu, onDismissRequest = { currencyMenu = false }) {
                Cur.entries.forEach { c ->
                    DropdownMenuItem(
                        text = { Text("${c.symbol}  ${c.label}") },
                        onClick = { currencyMenu = false; vm.setCurrency(c.code); refreshWidget(); notify("Currency set to ${c.code}", null) },
                    )
                }
            }
        }
        Text("Changes how amounts are shown on this account. Existing entries are not converted.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))

            }
            Gap(12)
        }
        "data" -> SubPage("Data and backup", { page = "main" }) {
            AppCard {
        // ---------- data ----------
        SectionTitle("Your data")
        Text(if (local) "Kept on this phone only. Download a backup now and then, or sign in to have it saved for you."
            else "Saved to your account and synced to every phone you sign in on. Works offline too. A backup file is extra insurance.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Gap(8)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { exportLauncher.launch("budget-backup-${LocalDate.now()}.json") }) { Text("Download backup") }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }) { Text("Restore") }
        }
        OutlinedButton(onClick = { csvLauncher.launch("budget-${LocalDate.now()}.csv") }) {
            Text("Save as CSV (opens in Excel / Sheets)")
        }

            }
            Gap(12)
            AppCard {
                SectionTitle("Moving from another app?")
                Text("Export a CSV file from your old budget app, bank or spreadsheet, then open it here. You can check everything before it's added, and rows you already have are skipped.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Gap(8)
                CsvImportButton(vm, notify)
            }
            Gap(12)
        }
        "help" -> SubPage("Help and feedback", { page = "main" }) {
            AppCard {
        SectionTitle("Help")
        Text("Something not working, or an idea? Tell the developer. Every note is read.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Gap(8)
        var showFeedback by remember { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // the in-app form needs an account to send from
            if (!local) OutlinedButton(onClick = { showFeedback = true }) { Text("Send feedback") }
            TextButton(onClick = { sendFeedback(context) }) { Text(if (local) "Email the developer" else "Email instead") }
        }
        if (showFeedback) FeedbackDialog(
            email = user?.email,
            onDismiss = { showFeedback = false },
            onSend = { type, message, details, reply ->
                showFeedback = false
                val uid = user?.uid
                val task = app.budgettracker.android.data.Feedback.send(
                    type, message, details, if (reply && uid != null && user?.email != null) uid to user!!.email!! else null,
                )
                scope.launch {
                    // offline writes are kept by the phone and sent later, so don't wait forever
                    when (kotlinx.coroutines.withTimeoutOrNull(8000) { runCatching { task.await() }.isSuccess }) {
                        true -> notify("Thanks! Your feedback was sent", null)
                        false -> notify("Couldn't send your feedback. Please try again or use Email instead", null)
                        null -> notify("Saved. It will be sent when you're back online", null)
                    }
                }
            },
        )
        Text("App version ${BuildConfig.VERSION_NAME}", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

            }
            Gap(12)
            AppCard {
                SectionTitle("Privacy")
                Text("What is stored, and how to delete it.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Gap(8)
                OutlinedButton(onClick = {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://apps.spacecuriosity.com/budget-tracker/privacy/")))
                }) { Text("Open privacy policy") }
            }
        }
        "profile" -> SubPage("Profile", { page = "main" }) {
            AppCard {
                SectionTitle("Name")
                Text("Shown at the top of You. Kept on this phone.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Gap(8)
                var nameText by remember { mutableStateOf(ProfilePrefs.name.ifBlank { user?.displayName?.substringBefore(' ').orEmpty() }) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(nameText, { nameText = it.take(30) }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Your name") })
                    Button(onClick = { ProfilePrefs.set(context, nameText); notify("Name saved", null) }) { Text("Save") }
                }
            }
            Gap(12)
            if (local) LocalAccountCard(vm)
            else AppCard {
        SectionTitle("Account")
        Text(user?.email ?: "", fontSize = 14.sp)
        Gap(8)
        val activity = context as Activity
        var confirmDelete by remember { mutableStateOf(false) }
        var deleting by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { scope.launch { Auth.signOut(activity) } }) { Text("Sign out") }
            TextButton(onClick = { confirmDelete = true }, enabled = !deleting) {
                Text(if (deleting) "Deleting…" else "Delete account", color = MaterialTheme.colorScheme.error)
            }
        }
        if (confirmDelete) AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete your account?") },
            text = { Text("This permanently deletes all your entries, budget, buttons, learned categories and receipts from every phone, and removes your account. Download a backup first if you might want your data. Google will ask you to confirm your account.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false; deleting = true
                    vm.deleteAccount(activity) {
                        deleting = false
                        notify("Account not deleted. Check your connection and try again.", null)
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
            }
            Gap(12)
        }
        else -> Box(Modifier.fillMaxSize()) {
          Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // ----- who this is: tap for the profile -----
            val ember = LocalEmber.current
            val shown = ProfilePrefs.name.ifBlank { user?.displayName?.substringBefore(' ').orEmpty() }
            Hero(Modifier.clickable { page = "profile" }) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 14.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        PageTitle(shown.ifBlank { "You" })
                        Text(if (local) "On this phone only. Tap to sign in" else "Signed in with Google", fontSize = 16.sp, maxLines = 1)
                    }
                    Avatar(user?.photoUrl?.toString(), shown.firstOrNull() ?: user?.email?.firstOrNull() ?: '?', 56.dp, ember.pill, ember.pillInk)
                }
            }
            SheetColumn {
            Column(Modifier.padding(horizontal = 22.dp).padding(top = 4.dp)) {
            // ----- the two themes (saved on this phone) -----
            SettingsHeader("Theme")
            val nowDark = isDarkAppearance()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ThemeMode.entries.forEach { m ->
                    ThemeCard(m, (m == ThemeMode.BLACK) == nowDark, Modifier.weight(1f)) { Appearance.set(context, m) }
                }
            }
            // ----- quick switches -----
            SettingsHeader("Alerts and security")
            Column {
                val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
                    if (ok) Reminder.set(context, enabled = true)
                    else notify("Notifications are turned off for Budget Tracker in your phone's settings", null)
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SettingIcon(Icons24.BELL)
                    Column(Modifier.weight(1f)) {
                        Text("Daily reminder", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        val at = java.time.LocalTime.of(Reminder.hour, Reminder.minute).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))
                        Text(if (Reminder.enabled) "Every day at $at, if nothing is logged yet" else "Off", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (Reminder.enabled) TextButton(onClick = {
                        android.app.TimePickerDialog(context, { _, h, m -> Reminder.set(context, hour = h, minute = m) }, Reminder.hour, Reminder.minute, false).show()
                    }) { Text("Time") }
                    androidx.compose.material3.Switch(checked = Reminder.enabled, onCheckedChange = { on ->
                        val needsPermission = android.os.Build.VERSION.SDK_INT >= 33 &&
                            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
                            android.content.pm.PackageManager.PERMISSION_GRANTED
                        if (!on) Reminder.set(context, enabled = false)
                        else if (needsPermission) notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        else Reminder.set(context, enabled = true)
                    })
                }
                var pendingAlert by remember { mutableStateOf("") }
                val alertsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
                    if (ok) { if (pendingAlert == "bills") Alerts.setBills(context, true) else Alerts.setLimits(context, true) }
                    else notify("Notifications are turned off for Budget Tracker in your phone's settings", null)
                }
                fun turnAlert(kind: String, on: Boolean) {
                    val needsPermission = android.os.Build.VERSION.SDK_INT >= 33 &&
                        androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (on && needsPermission) { pendingAlert = kind; alertsLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                    else if (kind == "bills") Alerts.setBills(context, on) else Alerts.setLimits(context, on)
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SettingIcon(Icons24.RECEIPT)
                    Column(Modifier.weight(1f)) {
                        Text("Bill alerts", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (Alerts.bills) "A morning heads-up when a bill or card payment is coming up" else "Off", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(checked = Alerts.bills, onCheckedChange = { turnAlert("bills", it) })
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SettingIcon(Icons24.TARGET)
                    Column(Modifier.weight(1f)) {
                        Text("Limit alerts", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (Alerts.limits) "A morning heads-up when a category reaches 80% or 100% of its limit" else "Off", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(checked = Alerts.limits, onCheckedChange = { turnAlert("limits", it) })
                }
                val weeklyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
                    if (ok) Weekly.set(context, true)
                    else notify("Notifications are turned off for Budget Tracker in your phone's settings", null)
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SettingIcon(Icons24.WEEK)
                    Column(Modifier.weight(1f)) {
                        Text("Weekly summary", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (Weekly.enabled) "Sunday at 6 PM: how your week went" else "Off", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(checked = Weekly.enabled, onCheckedChange = { on ->
                        val needsPermission = android.os.Build.VERSION.SDK_INT >= 33 &&
                            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
                            android.content.pm.PackageManager.PERMISSION_GRANTED
                        if (!on) Weekly.set(context, false)
                        else if (needsPermission) weeklyLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        else Weekly.set(context, true)
                    })
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SettingIcon(Icons24.LOCK)
                    Column(Modifier.weight(1f)) {
                        Text("App lock", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text("Ask for fingerprint or screen lock to open", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(checked = AppLock.enabled, onCheckedChange = { on ->
                        val a = context as? androidx.fragment.app.FragmentActivity
                        if (a == null || !AppLock.available(context)) {
                            notify("Set up a fingerprint or screen lock on this phone first", null)
                        } else {
                            // confirm it's really the owner before turning the lock on or off
                            AppLock.prompt(a) { AppLock.set(context, on) }
                        }
                    })
                }
            }
            Gap(12)
            // ----- pages -----
            val rows = listOf(
                Triple("Budget and buttons", if (settings.budget > 0) moneyShort(settings.budget) else "Not set", "budget"),
                Triple("Bills and subscriptions", if (settings.recurring.isEmpty()) "None yet" else "${settings.recurring.size}", "bills"),
                Triple("Categories", if (settings.customCategories.isEmpty() && settings.learn.isEmpty()) "Add your own" else "${settings.customCategories.size} yours", "categories"),
                Triple("Payment methods", settings.defaultPaidWith.ifBlank { null }?.let { "Default: $it" } ?: "Cards, cash and more", "payments"),
                Triple("Currency and region", CurrencyPref.current.code, "currency"),
                Triple("Currency converter", "Daily rates", "converter"),
                Triple("Data and backup", "Export, import", "data"),
                Triple("Help and feedback", "v${BuildConfig.VERSION_NAME}", "help"),
            )
            SettingsHeader("Manage")
            val pageIcons = mapOf(
                "budget" to Icons24.WALLET, "bills" to Icons24.REPEAT, "categories" to Icons24.TAG, "payments" to Icons24.CARD, "currency" to Icons24.GLOBE, "converter" to Icons24.SWAP,
                "data" to Icons24.DOWNLOAD, "help" to Icons24.HELP,
            )
            rows.forEach { (title, value, key) ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { page = key }.height(58.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    SettingIcon(pageIcons[key] ?: Icons24.CHEVRON)
                    Text(title, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(value, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    PathIcon(Icons24.CHEVRON, MaterialTheme.colorScheme.onSurfaceVariant, 16.dp, 2.2f)
                }
            }
            if (!local) {
                Gap(20)
                Box(
                    Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(cardColor())
                        .clickable { scope.launch { Auth.signOut(activity) } },
                    contentAlignment = Alignment.Center,
                ) { Text("Sign out", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) }
            }
            BottomSpace()
            }
            }
          }
          StatusStrip()
        }
    }
    }
}

/** One of the two themes as a small picture of itself. */
@Composable
private fun ThemeCard(mode: ThemeMode, chosen: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val black = mode == ThemeMode.BLACK
    val shape = RoundedCornerShape(24.dp)
    val ink = if (black) Color.White else Color(0xFF1C1614)
    Column(
        modifier.clip(shape).background(if (black) Color.Black else Color.White)
            .border(if (chosen) 3.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, shape)
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onPick).padding(14.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(14.dp)).background(if (black) Color(0xFF1A1A1A) else Color(0xFFCF400C)).padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) { Box(Modifier.fillMaxWidth(0.6f).height(8.dp).clip(CircleShape).background(if (black) EmberOnBlack else Color.White)) }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(mode.label, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ink)
            if (chosen) PathIcon(Icons24.CHECK, MaterialTheme.colorScheme.primary, 20.dp, 2.6f)
        }
    }
}

/** Profile, when the app is used without an account: sign in and keep everything, or delete it. */
@Composable
private fun LocalAccountCard(vm: BudgetViewModel) {
    val activity = LocalContext.current as Activity
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    AppCard {
        SectionTitle("No account")
        Text("Your budget is kept on this phone only. If the phone is lost or the app is removed, it's gone unless you have a backup.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Gap(6)
        Text("Sign in with Google to save it to your account, use it on other phones and attach receipts. Everything you've added comes along.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        error?.let { Text(it, Modifier.padding(top = 8.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.error) }
        Gap(8)
        Button(enabled = !busy, onClick = {
            busy = true; error = null
            scope.launch {
                Auth.signIn(activity).onFailure {
                    if (Auth.cancelled(it)) return@onFailure
                    app.budgettracker.android.data.Report.problem("sign in", it)
                    val (msg, code) = Auth.describeFailure(it)
                    error = "$msg (code: $code)"
                }
                busy = false
            }
        }) { Text(if (busy) "Signing in…" else "Sign in with Google") }
        TextButton(onClick = { confirmDelete = true }) { Text("Delete everything on this phone", color = MaterialTheme.colorScheme.error) }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete everything?") },
        text = { Text("This permanently deletes all your entries, budget, bills and settings kept in the app on this phone. There is no other copy unless you downloaded a backup.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteLocal() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

/**
 * Opens the phone's email app with the app version and phone details filled in.
 * Nothing is sent until the person presses Send, and they can edit or remove any of it.
 */
private fun sendFeedback(context: android.content.Context) {
    val body = """
        |What happened (or what you'd like):
        |
        |
        |---
        |App ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})
        |Phone: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}
        |Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})
    """.trimMargin()
    // Subject and body go inside the mailto link itself: Gmail ignores them when they are sent as separate extras.
    val uri = android.net.Uri.parse(
        "mailto:contact@spacecuriosity.com?subject=${android.net.Uri.encode("Budget Tracker feedback")}&body=${android.net.Uri.encode(body)}",
    )
    val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO, uri)
    runCatching { context.startActivity(intent) }.onFailure {
        android.widget.Toast.makeText(context, "No email app found. Write to contact@spacecuriosity.com", android.widget.Toast.LENGTH_LONG).show()
    }
}

/** A settings page: a back button, a title, and the cards you pass in. */
@Composable
private fun SubPage(title: String, onBack: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        TextButton(onClick = onBack, Modifier.padding(top = 4.dp)) { Text("‹ Back", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        PageTitle(title, Modifier.padding(start = 4.dp))
        Gap(14)
        content()
        BottomSpace()
    }
}

/** Title above a group of settings. */
@Composable
private fun SettingsHeader(text: String) = BlockTitle(text, Modifier.padding(top = 22.dp, bottom = 10.dp))
