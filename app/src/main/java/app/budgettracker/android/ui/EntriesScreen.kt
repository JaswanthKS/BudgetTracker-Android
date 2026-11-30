package app.budgettracker.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.DAY_HEADER_FMT
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.money
import java.time.LocalDate

/** Every entry, newest day first. Tap one to edit, change category, or delete. */
@Composable
fun EntriesScreen(vm: BudgetViewModel, notify: Notify) {
    val items by vm.items.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<Expense?>(null) }
    val year = rememberToday().year

    val q = query.trim().lowercase()
    val shown = remember(items, q) { if (q.isEmpty()) items else items.filter { "${it.name} ${it.category}".lowercase().contains(q) } }
    // grouped and sorted once per change, not on every scroll frame
    val days = remember(shown) {
        shown.groupBy { it.date }.toSortedMap(compareByDescending { it })
            .mapValues { (_, v) -> v.sortedByDescending { it.createdAt } to v.sumOf { it.amount } }
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(16.dp),
            placeholder = { Text("Search entries (e.g. coffee, groceries)") }, singleLine = true,
        )
        if (q.isNotEmpty()) Text("${shown.size} matches · ${money(shown.sumOf { it.amount })}",
            Modifier.padding(horizontal = 16.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (days.isEmpty()) Text(if (q.isEmpty()) "No entries yet." else "No matches.", Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.fillMaxSize()) {
            days.forEach { (date, group) ->
                val (list, dayTotal) = group
                item(key = "h$date") {
                    val d = LocalDate.parse(date)
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(d.format(DAY_HEADER_FMT) + if (d.year != year) " ${d.year}" else "",
                                Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text(money(dayTotal), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                items(list, key = { it.id }) { e ->
                    Row(
                        Modifier.fillMaxWidth().clickable { editing = e }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name)
                            Text(e.category, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(money(e.amount))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }

    editing?.let { e ->
        EditExpenseDialog(
            expense = e,
            onDismiss = { editing = null },
            onSave = { updated, catChanged ->
                vm.update(e, updated)
                if (catChanged) {
                    val n = vm.learn(updated.name, updated.category)
                    notify("${updated.name} is now always ${updated.category}" + if (n > 0) " · fixed $n past" else "", null)
                } else notify("Saved") { vm.update(updated, e) }
                editing = null
            },
            onDelete = {
                vm.remove(listOf(e))
                notify("Deleted ${e.name}") { vm.restore(listOf(e)) }
                editing = null
            },
        )
    }
}
