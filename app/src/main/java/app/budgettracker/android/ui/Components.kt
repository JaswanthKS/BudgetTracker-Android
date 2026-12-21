package app.budgettracker.android.ui

import app.budgettracker.android.data.CurrencyPref
import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.budgettracker.android.data.Categories
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.PaidWith
import app.budgettracker.android.data.round2
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.util.Locale

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
}

/** Tap to open a list of categories. */
@Composable
fun CategoryPicker(
    current: String, onPick: (String) -> Unit, color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    chip: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            "$current ▾", color = color, fontSize = if (chip) 12.sp else 14.sp,
            fontWeight = if (chip) FontWeight.SemiBold else FontWeight.Normal,
            modifier = if (chip) Modifier.padding(top = 4.dp).clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.12f))
                .clickable { open = true }.padding(vertical = 4.dp, horizontal = 10.dp)
            else Modifier.clickable { open = true }.padding(vertical = 4.dp, horizontal = 2.dp),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Categories.names.forEach { c ->
                DropdownMenuItem(text = { Text(c) }, onClick = { open = false; if (c != current) onPick(c) })
            }
        }
    }
}

/**
 * "Paid with" dropdown: Not set, Cash, Credit card, Debit card, Gift card, Rewards, Other.
 * [current] is "" when nothing is picked.
 */
@Composable
fun PaidWithPicker(current: String, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
                .clickable { open = true }.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Paid with", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                current.ifBlank { PaidWith.NOT_SET }, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                color = if (current.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
            Text(" ▾", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (listOf("") + PaidWith.options).forEach { o ->
                DropdownMenuItem(
                    text = { Text(o.ifBlank { PaidWith.NOT_SET }, fontWeight = if (o == current) FontWeight.SemiBold else FontWeight.Normal) },
                    trailingIcon = if (o == current) { { Text("✓", color = MaterialTheme.colorScheme.primary) } } else null,
                    onClick = { open = false; onPick(o) },
                )
            }
        }
    }
}

fun pickDate(context: Context, initial: LocalDate, onPick: (LocalDate) -> Unit) {
    DatePickerDialog(context, { _, y, m, d -> onPick(LocalDate.of(y, m + 1, d)) },
        initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
}

fun dateChipLabel(d: LocalDate, today: LocalDate): String = when (d) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> app.budgettracker.android.data.Period.DAY.longLabel(d)
}

/** Edit name, amount, date, category, how it was paid, unaccounted or receipts of one entry, or delete it. */
@Composable
fun EditExpenseDialog(
    expense: Expense,
    receipts: ReceiptEditor,
    onDismiss: () -> Unit,
    onSave: (Expense, categoryChanged: Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(expense.name) }
    var amount by remember { mutableStateOf(fmt2(expense.amount)) }
    var date by remember { mutableStateOf(LocalDate.parse(expense.date)) }
    var category by remember { mutableStateOf(expense.category) }
    var note by remember { mutableStateOf(expense.note) }
    var unaccounted by remember { mutableStateOf(expense.unaccounted) }
    var owedBy by remember { mutableStateOf(expense.owedBy) }
    var paidWith by remember { mutableStateOf(expense.paidWith) }
    val amt = amount.toDoubleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit entry") },
        text = {
            // scrolls on small phones now that receipts can make it taller
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Item") }, singleLine = true)
                OutlinedTextField(
                    amount, { amount = it }, label = { Text("Amount (${CurrencyPref.current.symbol})") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = amt == null || amt <= 0,
                )
                OutlinedTextField(note, { note = it.take(100) }, label = { Text("Note (optional)") }, singleLine = true)
                OutlinedButton(onClick = { pickDate(context, date) { date = it } }) { Text(dateChipLabel(date, LocalDate.now())) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Category: ")
                    CategoryPicker(category, { category = it }, MaterialTheme.colorScheme.primary)
                }
                if (category != expense.category)
                    Text("Every “${name.trim()}” will use this category from now on.", fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!expense.income) {
                    PaidWithPicker(paidWith, { paidWith = it })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Unaccounted")
                            Text("Not counted in your budget or totals", fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = unaccounted, onCheckedChange = { unaccounted = it })
                    }
                    if (unaccounted)
                        OutlinedTextField(owedBy, { owedBy = it.take(30) }, label = { Text("Who will pay you back? (optional)") }, singleLine = true)
                }
                ReceiptsField(receipts, Modifier.padding(top = 4.dp))
            }
        },
        confirmButton = {
            TextButton(
                // wait for a receipt that's still uploading; one that failed must be retried or removed first
                enabled = amt != null && amt > 0 && name.isNotBlank() && !receipts.busy && !receipts.hasFailed,
                onClick = {
                    val owed = if (unaccounted) owedBy.trim() else ""
                    onSave(
                        expense.copy(
                            name = name.trim(), amount = round2(amt ?: expense.amount), date = date.toString(), category = category,
                            note = note.trim(), unaccounted = unaccounted, owedBy = owed,
                            settled = expense.settled && owed.isNotEmpty() && owed == expense.owedBy,
                            receipts = receipts.receipts, paidWith = if (expense.income) expense.paidWith else paidWith,
                        ),
                        category != expense.category,
                    )
                },
            ) { Text(if (receipts.busy) "Uploading…" else "Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/**
 * Small dialog for entering an amount (and optionally a name and date): used for adding income
 * and for adding to a savings goal. [allowNegative] lets "-50" take money back out.
 */
@Composable
fun AmountDialog(
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, amount: Double, date: LocalDate) -> Unit,
    nameLabel: String? = null,
    initialName: String = "",
    showDate: Boolean = false,
    allowNegative: Boolean = false,
    hint: String? = null,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialName) }
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    val amt = amount.toDoubleOrNull()
    val valid = amt != null && amt != 0.0 && (allowNegative || amt > 0) && (nameLabel == null || name.isNotBlank())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (nameLabel != null) OutlinedTextField(name, { name = it }, label = { Text(nameLabel) }, singleLine = true)
                OutlinedTextField(
                    amount, { amount = it }, label = { Text("Amount (${CurrencyPref.current.symbol})") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                if (showDate) OutlinedButton(onClick = { pickDate(context, date) { date = it } }) { Text(dateChipLabel(date, LocalDate.now())) }
                if (hint != null) Text(hint, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(name.trim(), round2(amt ?: 0.0), date) }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

data class Bar(val key: LocalDate, val label: String, val value: Double)

/** Simple column chart; tap a column to select that period. */
@Composable
fun BarChart(
    bars: List<Bar>, selected: LocalDate, onSelect: (LocalDate) -> Unit, valueLabel: (Double) -> String,
    barColor: Color = MaterialTheme.colorScheme.primary,
    idleColor: Color = MaterialTheme.colorScheme.secondaryContainer,
) {
    val max = (bars.maxOfOrNull { it.value } ?: 0.0).coerceAtLeast(1.0)
    val on = barColor
    val off = idleColor
    Column {
        Row(
            Modifier.fillMaxWidth().height(160.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            bars.forEachIndexed { idx, b ->
                val isSel = b.key == selected
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable { onSelect(b.key) },
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (isSel && b.value > 0)
                        Text(valueLabel(b.value), Modifier.wrapContentWidth(if (idx == bars.lastIndex) Alignment.End else Alignment.CenterHorizontally, unbounded = true),
                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            overflow = TextOverflow.Visible, softWrap = false)
                    Box(
                        Modifier.fillMaxWidth()
                            .fillMaxHeight((b.value / max * 0.82).toFloat().coerceAtLeast(0.012f))
                            // rounded pill bars (Material 3 Expressive)
                            .background(if (isSel) on else if (b.value <= 0) off.copy(alpha = off.alpha * 0.35f) else off, RoundedCornerShape(50)),
                    )
                }
            }
        }
        Gap(2)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            bars.forEachIndexed { i, b ->
                val isSel = b.key == selected
                val show = isSel || bars.size <= 7 || (bars.size - 1 - i) % 2 == 0
                Text(
                    if (show) b.label else "", Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp,
                    maxLines = 1, softWrap = false,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun Gap(h: Int = 16) = Spacer(Modifier.height(h.dp))

/** Today's date that rolls over at midnight, even if the app stays open. */
@Composable
fun rememberToday(): LocalDate {
    val today by produceState(LocalDate.now()) {
        while (true) {
            delay(30_000)
            val now = LocalDate.now()
            if (now != value) value = now
        }
    }
    return today
}

fun fmt2(x: Double): String = String.format(Locale.US, "%.2f", x)
