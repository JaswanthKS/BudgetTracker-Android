package app.budgettracker.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.Categories
import app.budgettracker.android.data.DAY_HEADER_FMT
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.MonthStart
import app.budgettracker.android.data.PaidWith
import app.budgettracker.android.data.Tags
import app.budgettracker.android.data.money
import app.budgettracker.android.data.monthStartOf
import java.time.LocalDate

private val PERIODS = listOf("This month", "Last month", "This year", "Last year", "All time")
private val SORTS = listOf("Newest", "Oldest", "Largest")

/** One block of the list: a heading (day or "Largest first") and its entries. */
private class Section(val key: String, val title: String, val total: Double, val list: List<Expense>)

@OptIn(ExperimentalMaterial3Api::class)
/** Every entry, grouped by day. Search, pick a period or category, or sort by size. Tap one to edit. The Unaccounted chip switches to spending kept out of the budget. */
@Composable
fun EntriesScreen(vm: BudgetViewModel, notify: Notify, onAddOn: (LocalDate) -> Unit = {}) {
    val counted by vm.items.collectAsStateWithLifecycle()
    val unaccounted by vm.unaccounted.collectAsStateWithLifecycle()
    var showUn by rememberSaveable { mutableStateOf(false) }
    val items = if (showUn) unaccounted else counted
    var query by rememberSaveable { mutableStateOf("") }
    var periodIdx by rememberSaveable { mutableStateOf(0) }
    var catIdx by rememberSaveable { mutableStateOf(0) }
    // the payment method to show: null = any, "" = entries with none set
    var payFilter by rememberSaveable { mutableStateOf<String?>(null) }
    // the tag to show; null = any
    var tagFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    var sortIdx by rememberSaveable { mutableStateOf(0) }
    var editing by remember { mutableStateOf<Expense?>(null) }
    val today = rememberToday()

    val categoryOptions = listOf("All categories") + Categories.names
    // methods in use now, plus any older ones that entries still carry
    val methods = PaidWith.methods
    val payLabels = remember(items, methods, payFilter) {
        val used = items.map { it.paidWith }.filter { it.isNotBlank() }.toSet()
        (methods.filter { !it.hidden || it.label in used }.map { it.label } + used.sorted() + listOfNotNull(payFilter?.ifBlank { null })).distinct()
    }
    val payOptions = listOf("Any payment") + payLabels + PaidWith.NOT_SET
    val payIdx = when (val f = payFilter) { null -> 0; "" -> payOptions.lastIndex; else -> payLabels.indexOf(f) + 1 }
    val allTags = remember(items, tagFilter) { (Tags.recent(items) + listOfNotNull(tagFilter)).distinct() }
    val q = query.trim().lowercase()
    val shown = remember(items, q, periodIdx, catIdx, payFilter, tagFilter, today, categoryOptions, MonthStart.day) {
        val (from, until) = when (periodIdx) {
            0 -> monthStartOf(today) to today.plusDays(1)
            1 -> monthStartOf(today).minusMonths(1) to monthStartOf(today)
            2 -> today.withDayOfYear(1) to today.plusDays(1)
            3 -> today.withDayOfYear(1).minusYears(1) to today.withDayOfYear(1)
            else -> LocalDate.of(2000, 1, 1) to LocalDate.of(2100, 1, 1)
        }
        val a = from.toString(); val z = until.toString()
        val cat = if (catIdx == 0) null else categoryOptions.getOrNull(catIdx)
        items.filter {
            it.date >= a && it.date < z && (cat == null || it.category == cat) && (payFilter == null || it.paidWith == payFilter) &&
                (tagFilter == null || tagFilter in it.tags) &&
                (q.isEmpty() || "${it.name} ${it.category} ${it.note} ${it.paidWith} ${it.tags.joinToString(" ") { t -> "#$t" }}".lowercase().contains(q))
        }
    }
    val total = remember(shown) { shown.sumOf { it.amount } }
    // grouped and sorted once per change, not on every scroll frame
    val sections = remember(shown, sortIdx) {
        if (sortIdx == 2) listOf(Section("largest", "Largest first", total, shown.sortedByDescending { it.amount }))
        else {
            val order: Comparator<String> = if (sortIdx == 0) compareByDescending { it } else compareBy { it }
            shown.groupBy { it.date }.toSortedMap(order).map { (d, v) ->
                Section(d, LocalDate.parse(d).let { it.format(DAY_HEADER_FMT) + if (it.year != today.year) " ${it.year}" else "" },
                    v.sumOf { it.amount }, v.sortedByDescending { it.createdAt })
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            PageTitle("Entries", Modifier.weight(1f))
            ConnectedButtonGroup(listOf("List", "Calendar"), if (calendar) 1 else 0, { calendar = it == 1 }, Modifier.width(204.dp), height = 40.dp, fontSize = 13)
        }
        if (calendar) {
            CalendarPane(counted, settings.recurring, today, onAddOn) { editing = it }
        } else {
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp),
            placeholder = { Text("Search name, category, note, card or #tag") }, singleLine = true, shape = RoundedCornerShape(16.dp),
            leadingIcon = { PathIcon(Icons24.SEARCH, MaterialTheme.colorScheme.onSurfaceVariant, 18.dp, 2f) },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterDropdown("Period", PERIODS, periodIdx, { periodIdx = it }, Modifier.weight(1f))
            FilterDropdown("Category", categoryOptions, catIdx.coerceIn(0, categoryOptions.lastIndex), { catIdx = it }, Modifier.weight(1.2f))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterDropdown("Paid with", payOptions, payIdx,
                { i -> payFilter = when (i) { 0 -> null; payOptions.lastIndex -> ""; else -> payOptions[i] } }, Modifier.weight(1.2f))
            FilterDropdown("Sort", SORTS, sortIdx, { sortIdx = it }, Modifier.weight(1f))
        }
        if (allTags.isNotEmpty()) FilterDropdown(
            "Tag", listOf("Any tag") + allTags.map { "#$it" }, tagFilter?.let { allTags.indexOf(it) + 1 } ?: 0,
            { i -> tagFilter = if (i == 0) null else allTags[i - 1] }, Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp),
        )
        ConnectedButtonGroup(
            listOf("Counted", "Unaccounted"), if (showUn) 1 else 0, { showUn = it == 1 },
            Modifier.padding(horizontal = 20.dp).padding(top = 10.dp), height = 42.dp, fontSize = 13,
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.Bottom) {
            Text("${shown.size} ${if (showUn) "unaccounted " else ""}entr${if (shown.size == 1) "y" else "ies"}", Modifier.weight(1f), fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(money(total), fontSize = 20.sp, fontWeight = FontWeight.Bold, style = Tnum)
        }
        if (sections.isEmpty()) EmptyState(
            if (items.isEmpty()) Icons24.PLUS else Icons24.SEARCH,
            if (items.isEmpty()) (if (showUn) "No unaccounted spending" else "No entries yet") else "Nothing matches",
            if (items.isEmpty()) (if (showUn) "Turn on Unaccounted when adding or editing an entry to keep it out of your budget." else "Tap + and type something like “coffee 4.50”.")
            else "Try another period, category, payment method or tag, or clear the search.",
        )
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            sections.forEach { s ->
                item(key = "h${s.key}") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 14.dp, bottom = 8.dp)) {
                        Text(s.title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (sortIdx != 2) Text(money(s.total), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, style = Tnum)
                    }
                }
                val n = s.list.size
                items(s.list.size, key = { s.list[it].id }) { i ->
                    val e = s.list[i]
                    val shape = groupShape(i, n)
                    val dismiss = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                        if (v == SwipeToDismissBoxValue.EndToStart) {
                            vm.remove(listOf(e))
                            notify("Deleted ${e.name}") { vm.restore(listOf(e)) }
                            true
                        } else false
                    })
                    SwipeToDismissBox(
                        state = dismiss,
                        // segmented list: rows sit a little apart
                        modifier = Modifier.padding(bottom = if (i < n - 1) SegmentGap else 0.dp),
                        enableDismissFromStartToEnd = false,
                        backgroundContent = {
                            if (dismiss.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                                Box(Modifier.fillMaxSize().clip(shape).background(MaterialTheme.colorScheme.error).padding(end = 24.dp),
                                    contentAlignment = Alignment.CenterEnd) {
                                    Text("Delete", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onError)
                                }
                            }
                        },
                    ) {
                        Box(Modifier.clip(shape).background(cardColor())) {
                            ExpenseRow(
                                e,
                                (if (sortIdx == 2) "${e.category} · ${LocalDate.parse(e.date).format(DAY_HEADER_FMT)}" else e.category) +
                                    (if (e.paidWith.isNotBlank()) " · ${e.paidWith}" else "") +
                                    extrasText(e) +
                                    (if (e.owedBy.isNotBlank()) (if (e.settled) " · ${e.owedBy} paid back" else " · ${e.owedBy} owes you") else "") +
                                    (if (e.note.isNotBlank()) " · ${e.note}" else ""),
                            ) { editing = e }
                        }
                    }
                }
            }
            item { BottomSpace() }
        }
        }
    }

    EditEntryHost(vm, notify, editing) { editing = null }
}
