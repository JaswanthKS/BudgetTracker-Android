package app.budgettracker.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.Categories
import app.budgettracker.android.data.CurrencyPref
import app.budgettracker.android.data.Every
import app.budgettracker.android.data.Period
import app.budgettracker.android.data.Recurring
import app.budgettracker.android.data.dueCharges
import app.budgettracker.android.data.looksLikeSubscription
import app.budgettracker.android.data.money
import app.budgettracker.android.data.moneyShort
import app.budgettracker.android.data.round2

/** Settings → Bills and subscriptions: what repeats, and what the subscriptions cost in a year. */
@Composable
fun BillsPage(vm: BudgetViewModel, notify: Notify, onBack: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val (subs, bills) = settings.recurring.sortedByDescending { it.yearly }.partition { it.subscription }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Recurring?>(null) }
    val yearly = subs.sumOf { it.yearly }

    SubPage(
        if (subs.isEmpty()) "Bills and subscriptions" else "Subscriptions, a year",
        if (subs.isEmpty()) "Added to your entries on the day" else "About ${money(yearly / 12)} a month for ${subs.size}",
        onBack, big = if (subs.isEmpty()) null else moneyShort(yearly),
    ) {
        if (settings.recurring.isEmpty()) QuietNote("Add rent, phone, Netflix or anything else that repeats. Each charge is added on its day, and subscriptions are totalled for the year.",
            Modifier.padding(bottom = 4.dp))
        if (subs.isNotEmpty()) BillList("Subscriptions", subs, first = true) { editing = it }
        if (bills.isNotEmpty()) BillList("Bills", bills, first = subs.isEmpty()) { editing = it }
        Gap(18)
        PageButton("Add a bill or subscription") { adding = true }
        if (settings.recurring.isNotEmpty()) QuietNote("Tap one to change or remove it. Removing it stops future charges; past ones stay in your entries.")
    }

    if (adding) BillDialog(vm, notify, null) { adding = false }
    editing?.let { BillDialog(vm, notify, it) { editing = null } }
}

@Composable
private fun BillList(title: String, list: List<Recurring>, first: Boolean, onOpen: (Recurring) -> Unit) {
    SettingsHeader(title, first)
    list.forEach { r ->
        SettingRow(r.name, "Next ${Period.DAY.longLabel(r.nextDue())}, every ${r.every.unit}", money(r.amount), strong = true,
            lead = { CategoryTile(Categories.of(r.name, emptyMap()), 44.dp) }) { onOpen(r) }
    }
}

/** Add a bill, or change or remove [old]. */
@Composable
private fun BillDialog(vm: BudgetViewModel, notify: Notify, old: Recurring?, onClose: () -> Unit) {
    val context = LocalContext.current
    val today = rememberToday()
    var name by remember { mutableStateOf(old?.name.orEmpty()) }
    var amount by remember { mutableStateOf(old?.let { fmt2(it.amount) }.orEmpty()) }
    var every by remember { mutableStateOf(old?.every ?: Every.MONTH) }
    var next by remember { mutableStateOf(old?.nextDue() ?: today) }
    // follows the name until the person flips it
    var subPicked by remember { mutableStateOf(old?.subscription) }
    val sub = subPicked ?: looksLikeSubscription(name)
    val amt = amount.toDoubleOrNull()
    // how many charges saving would add right away
    val past = remember(every, next, today) { dueCharges(Recurring.create("x", "x", 1.0, every, next, false), today, emptyMap()).first.size }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (old == null) "Add bill or subscription" else "Edit ${old.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name") }, placeholder = { Text("e.g. Netflix") })
                OutlinedTextField(
                    amount, { amount = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Amount") },
                    prefix = { Text(CurrencyPref.current.symbol) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                DropdownField(every.label, Every.entries.map { it.label }, { every = Every.entries[it] })
                OutlinedButton(onClick = { pickDate(context, next) { next = it } }, Modifier.fillMaxWidth()) {
                    Text("Next charge: ${dateChipLabel(next, today)}")
                }
                Text(
                    when {
                        past == 0 -> "Added to your entries on that day, then ${every.label.lowercase()}."
                        past == 1 && next == today -> "The first charge is added today."
                        past == 1 -> "One charge that has already come due is added now."
                        else -> "$past charges that have already come due are added now."
                    },
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Subscription")
                        Text("Something you could cancel. Counted in the yearly total.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = sub, onCheckedChange = { subPicked = it })
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && amt != null && round2(amt) > 0, onClick = {
                val n = vm.saveBill(old, name, round2(amt ?: 0.0), every, next, sub)
                notify("${name.trim()} saved" + when (n) { 0 -> ""; 1 -> " · 1 charge added"; else -> " · $n charges added" }, null)
                onClose()
            }) { Text(if (old == null) "Add" else "Save") }
        },
        dismissButton = {
            Row {
                if (old != null) TextButton(onClick = {
                    vm.removeRecurring(old.id)
                    notify("${old.name} removed") { vm.restoreBill(old) }
                    onClose()
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onClose) { Text("Cancel") }
            }
        },
    )
}
