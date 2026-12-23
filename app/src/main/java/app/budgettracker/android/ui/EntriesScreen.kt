package app.budgettracker.android.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import app.budgettracker.android.data.EntryGroup
import app.budgettracker.android.data.calendarMonth
import app.budgettracker.android.data.groupRepeats
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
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
private val MONTH_ONLY = DateTimeFormatter.ofPattern("MMMM", Locale.US)
private val MONTH_AND_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

/** One block of the list: a heading (day or "Largest first") and its entries. */
private class Section(val key: String, val title: String, val total: Double, val groups: List<EntryGroup>)

/**
 * Every entry, grouped by day, or a month calendar. Tap one to edit. Search and the other filters open from the top.
 * The Unaccounted chip switches to spending kept out of the budget. [start] is "search", "calendar", "unaccounted", "unaccounted-all" (every month) or "" for the list.
 */
@Composable
fun EntriesScreen(
    vm: BudgetViewModel, notify: Notify, start: String = "", onStartUsed: () -> Unit = {}, onAddOn: (LocalDate) -> Unit = {},
) {
    val counted by vm.items.collectAsStateWithLifecycle()
    val unaccounted by vm.unaccounted.collectAsStateWithLifecycle()
    var showUn by rememberSaveable { mutableStateOf(start.startsWith("unaccounted")) }
    val items = if (showUn) unaccounted else counted
    var query by rememberSaveable { mutableStateOf("") }
    var periodIdx by rememberSaveable { mutableStateOf(if (start == "unaccounted-all") PERIODS.lastIndex else 0) }
    var catIdx by rememberSaveable { mutableStateOf(0) }
    // the payment method to show: null = any, "" = entries with none set
    var payFilter by rememberSaveable { mutableStateOf<String?>(null) }
    // the tag to show; null = any
    var tagFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var calendar by rememberSaveable { mutableStateOf(start == "calendar") }
    var searching by rememberSaveable { mutableStateOf(start == "search") }
    var filtering by rememberSaveable { mutableStateOf(false) }
    // groups of repeats that are opened up
    var opened by rememberSaveable { mutableStateOf(listOf<String>()) }
    LaunchedEffect(Unit) { onStartUsed() }
    val settings by vm.settings.collectAsStateWithLifecycle()
    var sortIdx by rememberSaveable { mutableStateOf(0) }
    var editing by remember { mutableStateOf<Expense?>(null) }
    val today = rememberToday()
    // the calendar's month and chosen day
    var pickedText by rememberSaveable { mutableStateOf(today.toString()) }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val month = YearMonth.parse(monthText)
    val cal = remember(counted, settings.recurring, month, today) { calendarMonth(counted, settings.recurring, month, today) }
    fun goTo(to: YearMonth) {
        monthText = to.toString()
        // keep a day chosen that is on screen
        pickedText = (if (to == YearMonth.from(today)) today else to.atDay(1)).toString()
    }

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
        if (sortIdx == 2) listOf(Section("largest", "Largest first", total, shown.sortedByDescending { it.amount }.map { EntryGroup(listOf(it)) }))
        else {
            val order: Comparator<String> = if (sortIdx == 0) compareByDescending { it } else compareBy { it }
            shown.groupBy { it.date }.toSortedMap(order).map { (d, v) ->
                Section(d, LocalDate.parse(d).let { it.format(DAY_HEADER_FMT) + if (it.year != today.year) " ${it.year}" else "" },
                    v.sumOf { it.amount }, groupRepeats(v.sortedByDescending { it.createdAt }))
            }
        }
    }

    // the categories used most, as one-tap chips
    val topCats = remember(items) { items.groupingBy { it.category }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(5) }
    val picked = categoryOptions.getOrNull(catIdx)?.takeIf { catIdx > 0 }
    val chipCats = if (picked == null || picked in topCats) topCats else topCats + picked
    val filtered = periodIdx != 0 || payFilter != null || tagFilter != null || sortIdx != 0

    Column(Modifier.fillMaxSize()) {
        Hero {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    PageTitle(if (calendar) month.format(if (month.year == today.year) MONTH_ONLY else MONTH_AND_YEAR) else "Entries")
                    Text(
                        if (calendar) "${money(cal.total)}, ${cal.noSpendDays} no-spend day${if (cal.noSpendDays == 1) "" else "s"}"
                        else "${shown.size} ${if (showUn) "unaccounted" else PERIODS[periodIdx].lowercase()}, ${money(total)}",
                        fontSize = 16.sp, maxLines = 1,
                    )
                }
                if (calendar) {
                    if (month != YearMonth.from(today)) HeroButton(Icons24.CALENDAR, "Back to this month") { goTo(YearMonth.from(today)) }
                    HeroButton(Icons24.BACK, "Previous month") { goTo(month.minusMonths(1)) }
                    HeroButton(Icons24.CHEVRON, "Next month") { goTo(month.plusMonths(1)) }
                } else {
                    HeroButton(Icons24.SEARCH, "Search", on = searching) { searching = !searching; if (!searching) query = "" }
                    HeroButton(Icons24.FILTER, "Filters", on = filtering || filtered) { filtering = !filtering }
                }
            }
            HeroSegments(listOf("List", "Calendar"), if (calendar) 1 else 0, { calendar = it == 1 },
                Modifier.padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 18.dp))
        }
        SheetColumn(Modifier.weight(1f)) {
            if (calendar) {
                CalendarPane(counted, cal, LocalDate.parse(pickedText), today, { pickedText = it.toString() }, onAddOn) { editing = it }
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(top = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EmberChip("All", !showUn && catIdx == 0) { showUn = false; catIdx = 0 }
                    EmberChip("Unaccounted", showUn) { showUn = !showUn; catIdx = 0 }
                    chipCats.forEach { c ->
                        EmberChip(c, picked == c) { catIdx = if (picked == c) 0 else categoryOptions.indexOf(c).coerceAtLeast(0) }
                    }
                }
                if (searching) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                    OutlinedTextField(
                        query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 12.dp).focusRequester(focus),
                        placeholder = { Text("Name, category, note, card or #tag") }, singleLine = true, shape = RoundedCornerShape(20.dp),
                        leadingIcon = { PathIcon(Icons24.SEARCH, MaterialTheme.colorScheme.onSurfaceVariant, 18.dp, 2f) },
                    )
                }
                if (filtering) Column(Modifier.padding(horizontal = 22.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterDropdown("Period", PERIODS, periodIdx, { periodIdx = it }, Modifier.weight(1f))
                        FilterDropdown("Sort", SORTS, sortIdx, { sortIdx = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterDropdown("Category", categoryOptions, catIdx.coerceIn(0, categoryOptions.lastIndex), { catIdx = it }, Modifier.weight(1f))
                        FilterDropdown("Paid with", payOptions, payIdx,
                            { i -> payFilter = when (i) { 0 -> null; payOptions.lastIndex -> ""; else -> payOptions[i] } }, Modifier.weight(1f))
                    }
                    if (allTags.isNotEmpty()) FilterDropdown(
                        "Tag", listOf("Any tag") + allTags.map { "#$it" }, tagFilter?.let { allTags.indexOf(it) + 1 } ?: 0,
                        { i -> tagFilter = if (i == 0) null else allTags[i - 1] }, Modifier.fillMaxWidth(),
                    )
                    if (filtered) TextButton(onClick = { periodIdx = 0; sortIdx = 0; payFilter = null; tagFilter = null; catIdx = 0 }) { Text("Clear filters") }
                }
                // what people still owe, from any month
                val owed = remember(unaccounted) { unaccounted.filter { it.owedBy.isNotBlank() && !it.settled } }
                if (showUn && owed.isNotEmpty()) Column(Modifier.padding(horizontal = 24.dp).padding(top = 14.dp)) {
                    Text("Owed to you: ${money(owed.sumOf { it.amount })}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(owed.groupBy { it.owedBy }.map { (n, l) -> "$n ${money(l.sumOf { it.amount })}" }.joinToString(" · "),
                        fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (sections.isEmpty()) EmptyState(
                    if (items.isEmpty()) Icons24.PLUS else Icons24.SEARCH,
                    if (items.isEmpty()) (if (showUn) "No unaccounted spending" else "No entries yet") else "Nothing matches",
                    if (items.isEmpty()) (if (showUn) "Turn off “Count in budget” when adding an entry to keep it out of your budget." else "Tap + and type something like “coffee 4.50”.")
                    else "Try another period, category, payment method or tag, or clear the search.",
                )
                fun metaOf(e: Expense) =
                    (if (sortIdx == 2) "${e.category} · ${LocalDate.parse(e.date).format(DAY_HEADER_FMT)}" else e.category) +
                        (if (e.paidWith.isNotBlank()) " · ${e.paidWith}" else "") +
                        extrasText(e) +
                        (if (e.owedBy.isNotBlank()) (if (e.settled) " · ${e.owedBy} paid back" else " · ${e.owedBy} owes you") else "") +
                        (if (e.note.isNotBlank()) " · ${e.note}" else "")
                val delete = { e: Expense ->
                    vm.remove(listOf(e))
                    notify("Deleted ${e.name}") { vm.restore(listOf(e)) }
                }
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    sections.forEach { s ->
                        item(key = "h${s.key}") {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 18.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(s.title, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (sortIdx != 2) Text(money(s.total), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, style = Tnum)
                            }
                        }
                        s.groups.forEach { g ->
                            val many = g.entries.size > 1
                            val open = many && g.key in opened
                            if (many) item(key = "g${g.key}") {
                                ExpenseRow(g.asOne(), metaOf(g.first)) { opened = if (open) opened - g.key else opened + g.key }
                            }
                            if (!many || open) items(g.entries, key = { it.id }) { e ->
                                SwipeToDelete({ delete(e) }) {
                                    Column(if (many) Modifier.padding(start = 24.dp) else Modifier) {
                                        ExpenseRow(e, metaOf(e)) { editing = e }
                                        if (e.owedBy.isNotBlank() && !e.settled) TextButton(
                                            onClick = {
                                                val done = vm.setSettled(e, true)
                                                notify("${e.owedBy} paid back ${money(e.amount)}") { vm.setSettled(done, false) }
                                            },
                                            modifier = Modifier.padding(start = 70.dp),
                                        ) { Text("Mark as paid back") }
                                    }
                                }
                            }
                        }
                    }
                    item { BottomSpace() }
                }
            }
        }
    }

    EditEntryHost(vm, notify, editing) { editing = null }
}

/** Swipe a row to the left to delete it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val dismiss = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        if (v == SwipeToDismissBoxValue.EndToStart) { onDelete(); true } else false
    })
    SwipeToDismissBox(
        state = dismiss,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            if (dismiss.dismissDirection == SwipeToDismissBoxValue.EndToStart) Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.error).padding(end = 24.dp), contentAlignment = Alignment.CenterEnd,
            ) { Text("Delete", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onError) }
        },
    ) { Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) { content() } }
}
