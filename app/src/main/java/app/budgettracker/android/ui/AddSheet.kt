package app.budgettracker.android.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.PaidWith
import app.budgettracker.android.data.Tags
import app.budgettracker.android.data.money
import app.budgettracker.android.data.parseEntry
import app.budgettracker.android.data.spokenToEntry
import java.time.LocalDate

/**
 * The "+" sheet: type it naturally, see what was understood, pick a day, tap Add.
 * Your one-tap buttons live here too, so Home stays clean.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSheet(vm: BudgetViewModel, notify: Notify, startDate: String? = null, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val today = rememberToday()
    val tick = rememberTick()
    var text by rememberSaveable { mutableStateOf("") }
    // null = "today" (follows the clock); only set when another day is picked
    var pickedDate by rememberSaveable { mutableStateOf(startDate?.takeIf { it != today.toString() }) }
    val date = pickedDate?.let { LocalDate.parse(it) } ?: today
    // spending kept out of the budget and every total; switches back off for each new entry
    var unaccounted by rememberSaveable { mutableStateOf(false) }
    // who will pay it back (optional, only with Unaccounted); recent names are offered as one-tap chips
    var owedBy by rememberSaveable { mutableStateOf("") }
    // an optional note for this entry, e.g. "airport ride"; searchable in Entries
    var note by rememberSaveable { mutableStateOf("") }
    // labels like "goa-trip"; they go on every item typed above
    var tagText by rememberSaveable { mutableStateOf("") }
    val tags = Tags.fromText(tagText)
    val local by vm.local.collectAsStateWithLifecycle()
    // what the person said goes into the text box, to check before adding
    val listen = rememberVoiceEntry(notify) { heard ->
        val said = spokenToEntry(heard, PaidWith.all(settings.payMethods))
        if (said.isNotBlank()) text = if (text.isBlank()) said else text.trimEnd(' ', ',') + ", " + said
    }
    // how it was paid; null = not touched yet, so it follows the default method. "" = "Not set" was picked
    var pickedPay by rememberSaveable { mutableStateOf<String?>(null) }
    val paidWith = pickedPay ?: settings.defaultPaidWith
    val allUnaccounted by vm.unaccounted.collectAsStateWithLifecycle()
    val recentOwed = remember(allUnaccounted) {
        allUnaccounted.sortedByDescending { it.createdAt }.map { it.owedBy }.filter { it.isNotBlank() }.distinct().take(4)
    }
    val yesterday = today.minusDays(1)
    val parsed = remember(text, settings, today) {
        parseEntry(text, settings.presets, settings.learn, PaidWith.all(settings.payMethods), today)
    }
    val good = remember(parsed) { parsed.filter { it.ok } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // optional receipt photos / PDFs; uploaded to the person's Drive as soon as they're picked
    val receipts = rememberReceiptEditor(vm, emptyList(), Unit)

    /** null when the receipts are ready to save with the entry */
    fun receiptProblem(): String? = when {
        receipts.busy -> "Wait a moment, the receipt is still uploading"
        receipts.hasFailed -> "A receipt didn’t upload. Tap it to try again, or remove it"
        else -> null
    }

    /** " · Amex", when everything just added was paid the same way */
    fun paidLabel(made: List<Expense>): String =
        made.map { it.paidWith }.distinct().singleOrNull()?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""

    fun submit() {
        when {
            good.isEmpty() -> notify("Type something like “coffee 4.50”", null)
            good.size < parsed.size -> notify("Some items need an amount", null)
            receiptProblem() != null -> notify(receiptProblem()!!, null)
            else -> {
                val made = vm.add(parsed, date, unaccounted, owedBy, note, receipts.receipts, paidWith, tags)
                tick()
                onDismiss()
                notify(
                    "Added ${made.size} · ${money(made.sumOf { it.amount })}" + paidLabel(made) +
                        if (unaccounted) " · unaccounted" else (vm.limitWarning(made)?.let { " · $it" } ?: ""),
                ) { vm.remove(made) }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = sheetColor(),
        // sheetColor() isn't a theme color, so without this plain Text fell back to a dark ink on the dark sheet
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.padding(bottom = 12.dp).navigationBarsPadding().imePadding()) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("Add spending", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
            Text("Type or say one or more. They're sorted for you.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Gap(14)
            val fieldFill = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
            androidx.compose.material3.TextField(
                value = text, onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                placeholder = { Text("coffee 4.50, groceries 32") },
                trailingIcon = {
                    IconButton(onClick = listen, modifier = Modifier.semantics { contentDescription = "Say it" }) {
                        PathIcon(Icons24.MIC, MaterialTheme.colorScheme.primary, 24.dp, 2f)
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                colors = androidx.compose.material3.TextFieldDefaults.colors(
                    focusedContainerColor = fieldFill, unfocusedContainerColor = fieldFill,
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                ),
            )

            // what the app understood
            if (parsed.isNotEmpty()) {
                Gap(14)
                Text(
                    "${good.size} item${if (good.size == 1) "" else "s"} found", Modifier.padding(start = 4.dp, bottom = 8.dp),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // a segmented list: one rounded row per item
                Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                    parsed.forEachIndexed { i, p ->
                        if (p.ok) Row(
                            Modifier.fillMaxWidth().clip(groupShape(i, parsed.size))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CategoryTile(p.category, 40.dp)
                            Column(Modifier.weight(1f)) {
                                Text(p.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                CategoryPicker(p.category, { c ->
                                    vm.learn(p.name, c); notify("${p.name} is now always $c", null)
                                }, MaterialTheme.colorScheme.primary, chip = true)
                                // how it was paid and the day, when they were typed with the item
                                val typed = listOfNotNull(p.paidWith.ifBlank { null }, p.date?.let { dateChipLabel(it, today) },
                                    p.tags.joinToString(" ") { "#$it" }.ifBlank { null })
                                if (typed.isNotEmpty()) Text(typed.joinToString(" · "), Modifier.padding(top = 4.dp), fontSize = 12.sp,
                                    maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(money(p.amount), fontSize = 16.sp, fontWeight = FontWeight.Bold, style = Tnum)
                        } else Text(
                            "“${p.raw}” needs an amount", Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                            fontSize = 14.sp, color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (good.size > 1) Text("Total ${money(good.sumOf { it.amount })}", Modifier.padding(top = 4.dp), fontWeight = FontWeight.SemiBold)
                Gap(8)
                OutlinedTextField(
                    value = note, onValueChange = { note = it.take(100) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
                    label = { Text("Note (optional)") }, placeholder = { Text("e.g. airport ride") },
                )
                Gap(8)
                TagsField(tagText, { tagText = it }, recentTags(vm))
                if (!local) {
                    Gap(12)
                    ReceiptsField(receipts)
                }
            }

            Gap(14)
            Text("When", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Gap(6)
            val other = date != today && date != yesterday
            ConnectedButtonGroup(
                listOf("Yesterday", "Today", if (other) dateChipLabel(date, today) else "Pick date"),
                when { date == today -> 1; date == yesterday -> 0; else -> 2 },
                { i ->
                    when (i) {
                        0 -> { pickedDate = yesterday.toString() }
                        1 -> { pickedDate = null }
                        else -> { pickDate(context, date) { pickedDate = if (it == LocalDate.now()) null else it.toString() } }
                    }
                },
                fontSize = 13,
            )

            Gap(14)
            // how it was paid: one dropdown, like the concessions "Paid with" in A-List
            PaidWithPicker(paidWith, { pickedPay = it }, vm::addPayMethod)

            Gap(8)
            // keep it out of the budget: a switch row instead of a chip
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
                    .clickable { unaccounted = !unaccounted }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Don’t count in budget", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Saves it as unaccounted", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(checked = unaccounted, onCheckedChange = { unaccounted = it })
            }
            if (unaccounted) {
                Gap(8)
                OutlinedTextField(
                    value = owedBy, onValueChange = { owedBy = it.take(30) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
                    label = { Text("Who will pay you back? (optional)") }, placeholder = { Text("e.g. Ravi") },
                )
                if (recentOwed.isNotEmpty()) {
                    Gap(6)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        recentOwed.forEach { n -> SuggestionChip(onClick = { owedBy = n }, label = { Text(n) }) }
                    }
                }
            }

            if (settings.presets.isNotEmpty()) {
                Gap(14)
                Text("Quick add", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Gap(6)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    settings.presets.forEach { p ->
                        SuggestionChip(
                            onClick = {
                                val wait = receiptProblem()
                                if (wait != null) notify(wait, null)
                                else {
                                    val made = vm.addPreset(p, date, unaccounted, owedBy, note, receipts.receipts, paidWith, tags)
                                    tick()
                                    onDismiss()
                                    notify(
                                        "Added ${p.name} · ${money(p.amount)}" + paidLabel(made) +
                                            if (unaccounted) " · unaccounted" else (vm.limitWarning(made)?.let { " · $it" } ?: ""),
                                    ) { vm.remove(made) }
                                }
                            },
                            label = { Text("${p.name} · ${money(p.amount)}") },
                        )
                    }
                }
            }

        }
            // outside the scrolling part, so it is always visible above the keyboard
            Button(
                onClick = { submit() },
                enabled = !receipts.busy,
                modifier = Modifier.padding(horizontal = 20.dp).padding(top = 12.dp).fillMaxWidth().height(58.dp),
                shape = RoundedCornerShape(50),
            ) {
                PathIcon(Icons24.PLUS, MaterialTheme.colorScheme.onPrimary, 20.dp, 2.4f)
                if (receipts.busy) Text("  Uploading receipt…", fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                else Text(
                    (if (good.size > 1) "  Add ${good.size} items" else "  Add") +
                        (if (date == today) "" else " to ${dateChipLabel(date, today)}") +
                        (if (good.isNotEmpty()) " · ${money(good.sumOf { it.amount })}" else ""),
                    fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                )
            }
        }
    }
}
