package app.budgettracker.android.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.budgettracker.android.BudgetViewModel
import app.budgettracker.android.data.Categories
import app.budgettracker.android.data.Expense
import app.budgettracker.android.data.MonthStart
import app.budgettracker.android.data.Period
import app.budgettracker.android.data.budgetMonthOf
import app.budgettracker.android.data.budgetStatus
import app.budgettracker.android.data.effectiveBudget
import app.budgettracker.android.data.groupRepeats
import app.budgettracker.android.data.money
import app.budgettracker.android.data.moneyShort
import app.budgettracker.android.data.monthSpan
import app.budgettracker.android.data.runningTotals
import app.budgettracker.android.data.unaccountedGlance
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** "$1,026" large with ".55" smaller beside it, so the part that matters is read first. */
@Composable
private fun BigAmount(value: Double) {
    val text = money(value)
    val dot = text.lastIndexOf('.')
    val size = when { text.length > 12 -> 38; text.length > 9 -> 48; else -> 58 }
    Text(
        buildAnnotatedString {
            if (dot < 0) append(text) else {
                append(text.substring(0, dot))
                withStyle(SpanStyle(fontSize = (size * 0.55f).sp, letterSpacing = (-0.5).sp)) { append(text.substring(dot)) }
            }
        },
        fontSize = size.sp, fontWeight = FontWeight.Bold, letterSpacing = (-size * 0.04f).sp, maxLines = 1, softWrap = false,
    )
}

/** This month at a glance: what was spent, one-tap buttons and the latest entries. Everything else lives in Insights. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    vm: BudgetViewModel, notify: Notify,
    onSeeAll: () -> Unit, onSearch: () -> Unit, onCalendar: () -> Unit, onEditButtons: () -> Unit, onSetBudget: () -> Unit,
    /** true = open on every month, because someone still owes money from before this one */
    onUnaccounted: (allTime: Boolean) -> Unit,
) {
    val items by vm.items.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val unaccounted by vm.unaccounted.collectAsStateWithLifecycle()
    val syncError by vm.syncError.collectAsStateWithLifecycle()
    val local by vm.local.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Expense?>(null) }
    val today = rememberToday()
    val tick = rememberTick()
    val span = monthSpan(today)
    val budgetNow = remember(items, settings, today) { effectiveBudget(settings, items, budgetMonthOf(today)) }
    val b = remember(items, budgetNow, settings.recurring, today) { budgetStatus(items, budgetNow, today, settings.recurring) }
    val totals = remember(items, today, MonthStart.day) { runningTotals(items, today) }
    val e = LocalEmber.current

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // ---------- the month ----------
            Hero {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.height(44.dp).clip(CircleShape).background(e.heroChip).clickable(onClickLabel = "Open the calendar", onClick = onCalendar)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PathIcon(Icons24.CALENDAR, e.heroInk, 18.dp, 2f)
                        Text(
                            if (MonthStart.day > 1) Period.MONTH.longLabel(span.start) else today.month.getDisplayName(TextStyle.FULL, Locale.US),
                            fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    HeroButton(Icons24.SEARCH, "Search entries", onClick = onSearch)
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 26.dp)) {
                    Text("Spent this month", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    BigAmount(totals.lastOrNull() ?: 0.0)
                    Gap(10)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            when {
                                b == null -> "Set a budget"
                                b.left < 0 -> "${moneyShort(-b.left)} over budget"
                                else -> "${moneyShort(b.left)} left"
                            },
                            Modifier.clip(RoundedCornerShape(16.dp)).background(e.pill)
                                .then(if (b == null) Modifier.clickable(onClick = onSetBudget) else Modifier)
                                .padding(horizontal = 13.dp, vertical = 7.dp),
                            fontSize = 15.sp, fontWeight = FontWeight.Bold, color = e.pillInk, maxLines = 1,
                        )
                        if (b != null) Text(
                            if (b.left > 0) "${moneyShort(b.perDay)} a day" else "${b.daysLeft} day${if (b.daysLeft == 1) "" else "s"} to go",
                            fontSize = 15.sp, maxLines = 1,
                        )
                    }
                }
                SpendCurve(totals, span.length, budgetNow, Modifier.fillMaxWidth().padding(top = 12.dp).height(104.dp))
            }

            SheetColumn {
                Gap(24)
                syncError?.let {
                    Text(if (local) it else "Sync problem: $it", Modifier.padding(horizontal = 22.dp).padding(bottom = 16.dp),
                        color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                }

                // ---------- one-tap buttons: tap adds today, press and hold keeps it out of the budget ----------
                if (settings.presets.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                        settings.presets.forEach { p ->
                            Column(
                                Modifier.width(88.dp).clip(RoundedCornerShape(22.dp)).combinedClickable(
                                    onClick = {
                                        val made = vm.addPreset(p, today, paidWith = settings.defaultPaidWith)
                                        tick()
                                        notify("Added ${p.name} · ${money(p.amount)}" + (vm.limitWarning(made)?.let { " · $it" } ?: "")) { vm.remove(made) }
                                    },
                                    onLongClickLabel = "Add as unaccounted",
                                    onLongClick = {
                                        val made = vm.addPreset(p, today, unaccounted = true, paidWith = settings.defaultPaidWith)
                                        tick()
                                        notify("Added ${p.name} · ${money(p.amount)} · unaccounted") { vm.remove(made) }
                                    },
                                ).padding(vertical = 6.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CategoryTile(Categories.of(p.name, settings.learn), 58.dp)
                                Text(p.name, Modifier.padding(top = 7.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(money(p.amount), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, style = Tnum)
                            }
                        }
                        Column(
                            Modifier.width(88.dp).clip(RoundedCornerShape(22.dp)).clickable(onClick = onEditButtons).padding(vertical = 6.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            SettingIcon(Icons24.SLIDERS, MaterialTheme.colorScheme.onSurfaceVariant, 58.dp)
                            Text("Edit", Modifier.padding(top = 7.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                    Gap(20)
                }

                // ---------- latest ----------
                Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    BlockTitle("Latest", Modifier.weight(1f))
                    if (items.isNotEmpty()) TextButton(onClick = onSeeAll) { Text("See all", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                }
                if (items.isEmpty()) {
                    EmptyState(Icons24.PLUS, "Nothing yet", "Tap + and type something like “coffee 4.50”. Your totals will appear here.")
                } else {
                    val latest = remember(items) {
                        groupRepeats(items.sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.createdAt }).take(40)).take(6)
                    }
                    latest.forEach { g ->
                        androidx.compose.runtime.key(g.key) {
                            GroupedRow(g, { x ->
                                dateChipLabel(LocalDate.parse(x.date), today) + (if (x.paidWith.isNotBlank()) " · ${x.paidWith}" else "") +
                                    extrasText(x) + (if (x.note.isNotBlank()) " · ${x.note}" else "")
                            }) { editing = it }
                        }
                    }
                }

                // ---------- kept out of the budget: only when there is some, or someone still owes ----------
                remember(unaccounted, today, MonthStart.day) { unaccountedGlance(unaccounted, today) }?.let { g ->
                    Gap(14)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(24.dp)).background(cardColor())
                            .clickable(onClickLabel = "See unaccounted entries") { onUnaccounted(g.owedEarlier) }.padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Unaccounted", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(g.line, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (g.owers.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                        }
                        if (g.spent > 0) Text(money(g.spent), fontSize = 16.sp, fontWeight = FontWeight.Bold, style = Tnum, maxLines = 1)
                        PathIcon(Icons24.CHEVRON, MaterialTheme.colorScheme.onSurfaceVariant, 16.dp, 2.2f)
                    }
                }
                BottomSpace()
            }
        }
        StatusStrip()
    }

    EditEntryHost(vm, notify, editing) { editing = null }
}
