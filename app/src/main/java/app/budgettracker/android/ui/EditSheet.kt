package app.budgettracker.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.budgettracker.android.data.Categories
import app.budgettracker.android.data.CurrencyPref
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.PaidWith
import app.budgettracker.android.data.PayMethod
import app.budgettracker.android.data.Tags
import app.budgettracker.android.data.typedAmount
import java.time.LocalDate

/** A round icon button on the sheet. */
@Composable
private fun SheetButton(icon: String, label: String, tint: Color, enabled: Boolean = true, onClick: () -> Unit) = Box(
    Modifier.size(44.dp).clip(CircleShape).background(cardColor()).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { PathIcon(icon, tint.copy(alpha = if (enabled) 1f else 0.38f), 20.dp, 2f) }

/** One thing about the entry: what it is, what it's set to, and an arrow. */
@Composable
private fun DetailRow(icon: String, title: String, value: String, set: Boolean = true, onClick: () -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 54.dp).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SettingIcon(icon, size = 44.dp)
        Text(title, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(value, Modifier.widthIn(max = 180.dp), fontSize = 16.sp, color = if (set) MaterialTheme.colorScheme.onSurface else quiet,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        PathIcon(Icons24.CHEVRON, quiet, 16.dp, 2.2f)
    }
}

/**
 * Edit name, amount, date, category, tags, how it was paid, whether it counts, or receipts of one entry, split it, or delete it.
 * [receipts] is null without an account, since they are kept in the person's Google Drive.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditExpenseSheet(
    expense: Expense,
    receipts: ReceiptEditor?,
    recentTags: List<String>,
    onSplit: (Expense) -> Unit,
    onAddPayMethod: (PayMethod) -> String?,
    onDismiss: () -> Unit,
    onSave: (Expense, categoryChanged: Boolean) -> Unit,
    onDelete: () -> Unit,
    /** what to fill the form with; differs from [expense] when coming back from Split with unsaved changes */
    start: Expense = expense,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val today = rememberToday()
    var name by remember { mutableStateOf(start.name) }
    var amount by remember { mutableStateOf(fmt2(start.amount)) }
    var date by remember { mutableStateOf(LocalDate.parse(start.date)) }
    var category by remember { mutableStateOf(start.category) }
    var note by remember { mutableStateOf(start.note) }
    var unaccounted by remember { mutableStateOf(start.unaccounted) }
    var owedBy by remember { mutableStateOf(start.owedBy) }
    var paidWith by remember { mutableStateOf(start.paidWith) }
    var tags by remember { mutableStateOf(start.tags.joinToString(", ")) }
    // rows that turn into a text field when tapped
    var writingNote by remember { mutableStateOf(false) }
    var writingTags by remember { mutableStateOf(false) }
    var pickingCategory by remember { mutableStateOf(false) }
    val amt = typedAmount(amount)
    // wait for a receipt that's still uploading; one that failed must be retried or removed first
    val ready = amt != null && name.isNotBlank() && receipts?.busy != true && receipts?.hasFailed != true
    fun edited(): Expense {
        val owed = if (unaccounted) owedBy.trim() else ""
        return expense.copy(
            name = name.trim(), amount = amt ?: expense.amount, date = date.toString(), category = category,
            note = note.trim(), unaccounted = unaccounted, owedBy = owed,
            settled = expense.settled && owed.isNotEmpty() && owed == expense.owedBy,
            receipts = receipts?.receipts ?: expense.receipts, paidWith = if (expense.income) expense.paidWith else paidWith,
            tags = Tags.fromText(tags),
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = sheetColor(), contentColor = cs.onSurface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(Modifier.padding(bottom = 12.dp).navigationBarsPadding().imePadding()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Edit entry", Modifier.weight(1f), fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
                    if (!expense.income) SheetButton(Icons24.SPLIT, "Split this purchase", cs.onSurface, ready) { onSplit(edited()) }
                    SheetButton(Icons24.BIN, "Delete", cs.error, onClick = onDelete)
                }
                Gap(14)

                // ---------- what and how much: typed right where they are shown ----------
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(cardColor()).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CategoryTile(category, 54.dp)
                    Column(Modifier.weight(1f)) {
                        val base = LocalTextStyle.current
                        BasicTextField(
                            name, { name = it }, Modifier.fillMaxWidth().semantics { contentDescription = "Item" }, singleLine = true,
                            textStyle = base.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface), cursorBrush = SolidColor(cs.primary),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            decorationBox = { field ->
                                Box {
                                    if (name.isEmpty()) Text("What was it?", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant)
                                    field()
                                }
                            },
                        )
                        val ink = if (amt == null) cs.error else cs.onSurface
                        val big = base.copy(fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp, color = ink)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(CurrencyPref.current.symbol, style = big)
                            BasicTextField(
                                amount, { amount = it }, Modifier.weight(1f).semantics { contentDescription = "Amount" }, singleLine = true,
                                textStyle = big, cursorBrush = SolidColor(cs.primary), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                        }
                    }
                    PathIcon(Icons24.PEN, cs.onSurfaceVariant, 20.dp, 2f)
                }
                if (amt == null) Text("Enter an amount above zero", Modifier.padding(start = 4.dp, top = 6.dp), fontSize = 14.sp, color = cs.error)

                // ---------- when ----------
                Gap(14)
                val other = date != today && date != today.minusDays(1)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EmberChip("Today", date == today) { date = today }
                    EmberChip("Yesterday", date == today.minusDays(1)) { date = today.minusDays(1) }
                    EmberChip(if (other) dateChipLabel(date, today) else "Pick date", other) { pickDate(context, date) { date = it } }
                }

                // ---------- the rest ----------
                Gap(10)
                Box {
                    DetailRow(Icons24.TAG, "Category", category) { pickingCategory = true }
                    DropdownMenu(expanded = pickingCategory, onDismissRequest = { pickingCategory = false }) {
                        Categories.names.forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c, fontWeight = if (c == category) FontWeight.SemiBold else FontWeight.Normal) },
                                leadingIcon = { CategoryTile(c, 30.dp) }, onClick = { pickingCategory = false; category = c },
                            )
                        }
                    }
                }
                if (category != expense.category) Text("Every “${name.trim()}” will use this category from now on.",
                    Modifier.padding(start = 58.dp, bottom = 6.dp), fontSize = 13.sp, color = cs.onSurfaceVariant)
                if (!expense.income) PaidWithPicker(paidWith, { paidWith = it }, onAddPayMethod) { open ->
                    DetailRow(Icons24.CARD, "Paid with", paidWith.ifBlank { PaidWith.NOT_SET }, paidWith.isNotBlank(), open)
                }
                if (!writingNote) DetailRow(Icons24.NOTE, "Note", note.ifBlank { "Add" }, note.isNotBlank()) { writingNote = true }
                else {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                    OutlinedTextField(note, { note = it.take(100) }, Modifier.fillMaxWidth().padding(vertical = 4.dp).focusRequester(focus), singleLine = true, label = { Text("Note") })
                }
                if (!writingTags) {
                    val shown = Tags.fromText(tags).joinToString(" ") { "#$it" }
                    DetailRow(Icons24.STAR, "Tags", shown.ifEmpty { "Add" }, shown.isNotEmpty()) { writingTags = true }
                } else TagsField(tags, { tags = it }, recentTags)

                if (!expense.income) {
                    SwitchRow("Count in budget", if (unaccounted) "Unaccounted, not in your totals" else "", !unaccounted, { SettingIcon(Icons24.WALLET, size = 44.dp) }) { unaccounted = !it }
                    if (unaccounted) OutlinedTextField(owedBy, { owedBy = it.take(30) }, Modifier.fillMaxWidth().padding(vertical = 4.dp), singleLine = true,
                        label = { Text("Who will pay you back? (optional)") })
                }
                if (receipts != null) ReceiptsField(receipts, Modifier.padding(top = 4.dp))
            }
            // outside the scrolling part, so it is always visible above the keyboard
            Box(Modifier.padding(horizontal = 20.dp).padding(top = 14.dp)) {
                PageButton(if (receipts?.busy == true) "Uploading receipt…" else "Save", enabled = ready) { onSave(edited(), category != expense.category) }
            }
        }
    }
}
