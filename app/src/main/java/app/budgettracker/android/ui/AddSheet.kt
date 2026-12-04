package app.budgettracker.android.ui

import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.money
import app.budgettracker.android.data.parseEntry
import java.time.LocalDate

/**
 * The "+" sheet: type it naturally, see what was understood, pick a day, tap Add.
 * Your one-tap buttons live here too, so Home stays clean.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSheet(vm: BudgetViewModel, notify: Notify, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val today = rememberToday()
    val tick = rememberTick()
    var text by rememberSaveable { mutableStateOf("") }
    // null = "today" (follows the clock); only set when another day is picked
    var pickedDate by rememberSaveable { mutableStateOf<String?>(null) }
    val date = pickedDate?.let { LocalDate.parse(it) } ?: today
    // spending kept out of the budget and every total; switches back off for each new entry
    var unaccounted by rememberSaveable { mutableStateOf(false) }
    // who will pay it back (optional, only with Unaccounted); recent names are offered as one-tap chips
    var owedBy by rememberSaveable { mutableStateOf("") }
    // an optional note for this entry, e.g. "airport ride"; searchable in Entries
    var note by rememberSaveable { mutableStateOf("") }
    val allUnaccounted by vm.unaccounted.collectAsStateWithLifecycle()
    val recentOwed = remember(allUnaccounted) {
        allUnaccounted.sortedByDescending { it.createdAt }.map { it.owedBy }.filter { it.isNotBlank() }.distinct().take(4)
    }
    val yesterday = today.minusDays(1)
    val parsed = remember(text, settings) { parseEntry(text, settings.presets, settings.learn) }
    val good = remember(parsed) { parsed.filter { it.ok } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    fun submit() {
        when {
            good.isEmpty() -> notify("Type something like “coffee 4.50”", null)
            good.size < parsed.size -> notify("Some items need an amount", null)
            else -> {
                val made = vm.add(parsed, date, unaccounted, owedBy, note)
                tick()
                onDismiss()
                notify(
                    "Added ${made.size} · ${money(made.sumOf { it.amount })}" +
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
            Text("Add spending", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Gap(12)
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                placeholder = { Text("coffee 4.50, groceries 32") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )

            // what the app understood
            if (parsed.isNotEmpty()) {
                Gap(12)
                parsed.forEach { p ->
                    if (p.ok) Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CategoryTile(p.category, 36.dp)
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            CategoryPicker(p.category, { c ->
                                vm.learn(p.name, c); notify("${p.name} is now always $c", null)
                            }, MaterialTheme.colorScheme.primary)
                        }
                        Text(money(p.amount), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, style = Tnum)
                    } else Text(
                        "“${p.raw}” needs an amount", Modifier.padding(vertical = 6.dp),
                        fontSize = 14.sp, color = MaterialTheme.colorScheme.error,
                    )
                }
                if (good.size > 1) Text("Total ${money(good.sumOf { it.amount })}", Modifier.padding(top = 4.dp), fontWeight = FontWeight.SemiBold)
                Gap(8)
                OutlinedTextField(
                    value = note, onValueChange = { note = it.take(100) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
                    label = { Text("Note (optional)") }, placeholder = { Text("e.g. airport ride") },
                )
            }

            Gap(14)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(selected = unaccounted, onClick = { unaccounted = !unaccounted }, label = { Text("Unaccounted") })
                if (unaccounted) Text(
                    "Not counted in your budget or totals",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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

            Gap(14)
            Text("When", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Gap(6)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = date == today, onClick = { pickedDate = null }, label = { Text("Today") })
                FilterChip(selected = date == yesterday, onClick = { pickedDate = yesterday.toString() }, label = { Text("Yesterday") })
                val other = date != today && date != yesterday
                FilterChip(
                    selected = other,
                    onClick = { pickDate(context, date) { pickedDate = if (it == LocalDate.now()) null else it.toString() } },
                    label = { Text(if (other) dateChipLabel(date, today) else "Pick date") },
                    leadingIcon = { PathIcon(Icons24.CALENDAR, MaterialTheme.colorScheme.onSurface, 16.dp, 2f) },
                )
            }

            if (settings.presets.isNotEmpty()) {
                Gap(14)
                Text("Quick add", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Gap(6)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    settings.presets.forEach { p ->
                        SuggestionChip(
                            onClick = {
                                val made = vm.addPreset(p, date, unaccounted, owedBy, note)
                                tick()
                                onDismiss()
                                notify(
                                    "Added ${p.name} · ${money(p.amount)}" +
                                        if (unaccounted) " · unaccounted" else (vm.limitWarning(made)?.let { " · $it" } ?: ""),
                                ) { vm.remove(made) }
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
                modifier = Modifier.padding(horizontal = 20.dp).padding(top = 12.dp).fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Text(
                    if (date == today) "Add" else "Add to ${dateChipLabel(date, today)}",
                    fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
