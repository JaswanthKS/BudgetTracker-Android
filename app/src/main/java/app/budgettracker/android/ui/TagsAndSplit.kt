package app.budgettracker.android.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.CurrencyPref
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.MAX_SPLIT_PARTS
import app.budgettracker.android.data.Period
import app.budgettracker.android.data.SplitPart
import app.budgettracker.android.data.TagTotal
import app.budgettracker.android.data.Tags
import app.budgettracker.android.data.canSplit
import app.budgettracker.android.data.money
import app.budgettracker.android.data.splitRest
import java.time.LocalDate

/** Tags used lately, newest first, for one-tap picking. */
@Composable
fun recentTags(vm: BudgetViewModel): List<String> {
    val items by vm.items.collectAsStateWithLifecycle()
    val unaccounted by vm.unaccounted.collectAsStateWithLifecycle()
    return remember(items, unaccounted) { Tags.recent(items + unaccounted).take(6) }
}

/** A box for tags, with the recent ones underneath to tap on and off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagsField(text: String, onChange: (String) -> Unit, recent: List<String>) {
    val chosen = Tags.fromText(text)
    Column {
        OutlinedTextField(
            text, { onChange(it.take(120)) }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(16.dp),
            label = { Text("Tags (optional)") }, placeholder = { Text("e.g. goa-trip, work") },
        )
        if (recent.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            recent.forEach { t ->
                val on = t in chosen
                FilterChip(
                    selected = on, label = { Text("#$t") },
                    onClick = { onChange((if (on) chosen - t else chosen + t).joinToString(", ")) },
                )
            }
        }
    }
}

/**
 * Opens the phone's own speech screen and hands back what it heard. The phone does the listening,
 * so the app needs no microphone permission and never gets the recording.
 */
@Composable
fun rememberVoiceEntry(notify: Notify, onHeard: (String) -> Unit): () -> Unit {
    val heard by rememberUpdatedState(onHeard)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val said = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (r.resultCode == Activity.RESULT_OK && !said.isNullOrBlank()) heard(said)
    }
    return {
        val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say something like: coffee 4.50, taxi 20")
        AppLock.outForPicker = true
        try {
            launcher.launch(ask)
        } catch (e: ActivityNotFoundException) {
            AppLock.outForPicker = false
            notify("This phone has no voice typing. Try the microphone on your keyboard", null)
        }
    }
}

private class PartRow(name: String, amount: String, category: String, owed: Boolean = false) {
    var name by mutableStateOf(name)
    var amount by mutableStateOf(amount)
    var category by mutableStateOf(category)
    var owed by mutableStateOf(owed)
    var owedBy by mutableStateOf("")
    fun part() = SplitPart(name, amount.toDoubleOrNull() ?: 0.0, category, if (owed) owedBy else "")
}

/** Splits one purchase over categories, or with someone who owes you their share. The first part keeps the rest. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SplitDialog(e: Expense, onDismiss: () -> Unit, onSplit: (List<SplitPart>) -> Unit) {
    val rows = remember { mutableStateListOf(PartRow(e.name, "", e.category)) }
    val parts = rows.map { it.part() }
    val rest = splitRest(e.amount, parts)
    val named = rows.none { it.owed && it.owedBy.isBlank() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split ${money(e.amount)}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CategoryTile(e.category, 32.dp)
                    Column(Modifier.weight(1f)) {
                        Text(e.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("${e.category} · keeps the rest", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        money(maxOf(0.0, rest)), fontSize = 16.sp, fontWeight = FontWeight.Bold, style = Tnum,
                        color = if (rest <= 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (rest <= 0) Text("The parts add up to the whole amount or more. Leave something for the first one.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                rows.forEach { r ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(r.name, { r.name = it.take(60) }, Modifier.weight(1f), singleLine = true, label = { Text("Item") })
                        OutlinedTextField(
                            r.amount, { r.amount = it }, Modifier.width(104.dp), singleLine = true, label = { Text("Amount") },
                            prefix = { Text(CurrencyPref.current.symbol) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        CategoryPicker(r.category, { r.category = it }, MaterialTheme.colorScheme.primary)
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(selected = r.owed, onClick = { r.owed = !r.owed }, label = { Text("Owed to me") })
                            if (rows.size > 1) TextButton(onClick = { rows.remove(r) }) { Text("✕") }
                        }
                    }
                    if (r.owed) OutlinedTextField(
                        r.owedBy, { r.owedBy = it.take(30) }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Who owes you this?") }, placeholder = { Text("e.g. Ravi") },
                        supportingText = { Text("Saved as unaccounted, so it stays out of your budget") },
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (rows.size < MAX_SPLIT_PARTS - 1) OutlinedButton(onClick = { rows.add(PartRow(e.name, "", e.category)) }) { Text("+ Add part") }
                    // the same amount for everyone; any odd cent stays with the first part
                    OutlinedButton(onClick = {
                        val each = Math.floor(e.amount * 100 / (rows.size + 1)) / 100
                        rows.forEach { it.amount = fmt2(each) }
                    }) { Text("Split evenly") }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canSplit(e.amount, parts) && named, onClick = { onSplit(parts) }) { Text("Split into ${rows.size + 1}") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "Dec 1 – Dec 5", or one day. */
private fun span(t: TagTotal): String {
    val a = Period.DAY.longLabel(LocalDate.parse(t.from))
    return if (t.from == t.to) a else "$a – ${Period.DAY.longLabel(LocalDate.parse(t.to))}"
}

/** Every tag with its total. Tap one for its categories, and to rename or remove it. */
@Composable
fun TagsCard(vm: BudgetViewModel, notify: Notify, totals: List<TagTotal>) {
    var open by remember { mutableStateOf<String?>(null) }
    var all by remember { mutableStateOf(false) }
    AppCard {
        BlockTitle("Tags and trips")
        Text("All time, across every category.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        (if (all) totals else totals.take(6)).forEach { t ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { open = t.tag }, Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("#${t.tag}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("${span(t)} · ${t.count} entr${if (t.count == 1) "y" else "ies"}", fontSize = 12.sp, maxLines = 1,
                            fontWeight = FontWeight.Normal, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(money(t.total), fontSize = 15.sp, style = Tnum, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        if (totals.size > 6) TextButton(onClick = { all = !all }) { Text(if (all) "Show fewer" else "Show all ${totals.size}") }
    }
    val t = totals.firstOrNull { it.tag == open } ?: return
    var name by remember(t.tag) { mutableStateOf(t.tag) }
    val clean = Tags.clean(name)
    AlertDialog(
        onDismissRequest = { open = null },
        title = { Text("#${t.tag}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(money(t.total), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, style = Tnum)
                Text("${span(t)} · ${t.count} entr${if (t.count == 1) "y" else "ies"}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                t.byCategory.forEach { (c, v) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryTile(c, 28.dp)
                        Text(c, Modifier.weight(1f).padding(start = 10.dp), fontSize = 14.sp, maxLines = 1)
                        Text(money(v), fontSize = 14.sp, style = Tnum)
                    }
                }
                OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Tag name") })
            }
        },
        confirmButton = {
            TextButton(enabled = clean.isNotEmpty() && clean != t.tag, onClick = {
                vm.renameTag(t.tag, clean); open = null
                notify("Renamed to #$clean", null)
            }) { Text("Rename") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    vm.renameTag(t.tag, ""); open = null
                    notify("Removed #${t.tag}. The entries are still there", null)
                }) { Text("Remove tag", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { open = null }) { Text("Close") }
            }
        },
    )
}
