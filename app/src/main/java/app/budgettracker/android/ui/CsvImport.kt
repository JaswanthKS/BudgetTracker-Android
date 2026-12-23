package app.budgettracker.android.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.Cur
import app.budgettracker.android.data.CsvResult
import app.budgettracker.android.data.CurrencyPref
import app.budgettracker.android.data.Period
import app.budgettracker.android.data.csvToEntries
import app.budgettracker.android.data.guessColumns
import app.budgettracker.android.data.guessDayFirst
import app.budgettracker.android.data.hasNumericDates
import app.budgettracker.android.data.money
import app.budgettracker.android.data.readCsv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private const val MAX_BYTES = 8 * 1024 * 1024

/** Reads the picked file, or says in plain words why it can't be used. */
private fun load(context: Context, uri: Uri): Result<List<List<String>>> = runCatching {
    val bytes = (context.contentResolver.openInputStream(uri) ?: error("Couldn't open that file")).use { input ->
        val buf = java.io.ByteArrayOutputStream()
        val part = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(part)
            if (n < 0) break
            buf.write(part, 0, n)
            if (buf.size() > MAX_BYTES) error("That file is too big (over 8 MB)")
        }
        buf.toByteArray()
    }
    // .xlsx files are zip files, and those start with "PK"
    if (bytes.size > 1 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte())
        error("That's an Excel file. In Excel or Sheets, save it as CSV first")
    val rows = readCsv(String(bytes, Charsets.UTF_8))
    if (rows.size < 2 || rows[0].size < 2) error("No table found in that file")
    rows
}

/** The "Import from another app" row, and the check-before-adding screen it leads to. */
@Composable
fun CsvImportRow(vm: BudgetViewModel, notify: Notify) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<List<String>>?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                withContext(Dispatchers.IO) { load(context, uri) }
                    .onSuccess { rows = it }
                    .onFailure { notify(it.message ?: "Couldn't read that file", null) }
                busy = false
            }
        }
    }
    SettingRow("Import from another app", if (busy) "Reading…" else "Check every row before it’s added", lead = { TintTile(Icons24.SWAP, Tint.gold) }) {
        if (busy) return@SettingRow
        AppLock.outForPicker = true
        runCatching { pick.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")) }
            .onFailure { notify("Couldn't open your files", null) }
    }
    rows?.let { CsvImportDialog(vm, notify, it) { rows = null } }
}

@Composable
private fun CsvImportDialog(vm: BudgetViewModel, notify: Notify, rows: List<List<String>>, onClose: () -> Unit) {
    val head = rows[0]
    val body = remember(rows) { rows.drop(1) }
    var cols by remember { mutableStateOf(guessColumns(head)) }
    val dates = remember(cols.date) { if (cols.date < 0) emptyList() else body.mapNotNull { it.getOrNull(cols.date) } }
    val known = remember(dates) { guessDayFirst(dates) }
    val askOrder = known == null && remember(dates) { hasNumericDates(dates) }
    // when the file doesn't settle it, month first for people using dollars, day first for everyone else
    var dayFirstPicked by remember(cols.date) { mutableStateOf<Boolean?>(null) }
    val dayFirst = known ?: dayFirstPicked ?: (CurrencyPref.current != Cur.USD)
    var keep by remember { mutableStateOf(true) }
    val existing = remember { vm.allEntries() }
    val learn = remember { vm.settings.value.learn }
    val space = remember { vm.categorySpace() }

    // worked out away from the screen, so a long file doesn't freeze it
    val result by produceState<Pair<CsvResult, List<String>>?>(null, cols, dayFirst, keep) {
        value = null
        value = withContext(Dispatchers.Default) {
            val plain = csvToEntries(body, cols, dayFirst, existing, learn)
            val new = if (keep) plain.unknownCategories.take(space) else emptyList()
            (if (new.isEmpty()) plain else csvToEntries(body, cols, dayFirst, existing, learn, new.toSet())) to new
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Import from CSV") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Check that each part comes from the right column.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ColumnPick("Date", head, cols.date, false) { cols = cols.copy(date = it) }
                ColumnPick("Amount", head, cols.amount, false) { cols = cols.copy(amount = it) }
                ColumnPick("Item", head, cols.name, true) { cols = cols.copy(name = it) }
                ColumnPick("Category", head, cols.category, true) { cols = cols.copy(category = it) }
                if (askOrder) {
                    Text("Dates in this file are written as", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ConnectedButtonGroup(listOf("Month/day", "Day/month"), if (dayFirst) 1 else 0, { dayFirstPicked = it == 1 }, height = 42.dp, fontSize = 13)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val r = result
                when {
                    cols.date < 0 || cols.amount < 0 -> Text("Choose the date and amount columns.", fontSize = 14.sp, color = MaterialTheme.colorScheme.error)
                    r == null -> Text("Reading ${body.size} rows…", fontSize = 14.sp)
                    else -> {
                        val (found, new) = r
                        val income = found.entries.count { it.income }
                        Text(
                            "${found.entries.size - income} expense${if (found.entries.size - income == 1) "" else "s"}" + if (income > 0) " and $income income" else "",
                            fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        )
                        val left = listOfNotNull(
                            if (found.duplicates > 0) "${found.duplicates} already here" else null,
                            if (found.skipped > 0) "${found.skipped} without a date or amount, or transfers" else null,
                        )
                        if (left.isNotEmpty()) Text("Skipping ${left.joinToString(", and ")}.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        found.entries.take(4).forEach { e ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(e.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${Period.DAY.longLabel(LocalDate.parse(e.date))} ${e.date.take(4)} · ${if (e.income) "Income" else e.category}",
                                        fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text((if (e.income) "+" else "") + money(e.amount), Modifier.padding(start = 8.dp), fontSize = 14.sp, style = Tnum)
                            }
                        }
                        if (space > 0 && (new.isNotEmpty() || !keep)) Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Add the file's categories", fontSize = 14.sp)
                                Text(if (keep) "New: ${new.joinToString(", ")}" else "Items the app can't place go to Other", fontSize = 12.sp,
                                    maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = keep, onCheckedChange = { keep = it })
                        }
                        Text("Amounts are taken as ${CurrencyPref.current.code}. Nothing is converted.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            val r = result
            val n = r?.first?.entries?.size ?: 0
            TextButton(enabled = n > 0 && cols.date >= 0 && cols.amount >= 0, onClick = {
                if (r != null) {
                    vm.importEntries(r.first.entries, r.second)
                    notify("Imported $n entr${if (n == 1) "y" else "ies"}") { vm.remove(r.first.entries) }
                }
                onClose()
            }) { Text(if (n > 0) "Import $n" else "Import") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
private fun ColumnPick(label: String, head: List<String>, current: Int, optional: Boolean, onPick: (Int) -> Unit) {
    val names = head.mapIndexed { i, h -> h.ifBlank { "Column ${i + 1}" } }
    val options = if (optional) names + "None" else names
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(84.dp), fontSize = 14.sp)
        DropdownField(names.getOrNull(current) ?: if (optional) "None" else "Choose", options, { onPick(if (it == names.size) -1 else it) }, Modifier.weight(1f))
    }
}
