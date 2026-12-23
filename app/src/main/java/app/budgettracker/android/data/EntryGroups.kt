package app.budgettracker.android.data

import java.time.LocalDate

/** Entries shown as one row: the same thing bought more than once on a day, such as two dryers. */
class EntryGroup(val entries: List<Expense>) {
    val first: Expense get() = entries.first()
    val total: Double get() = round2(entries.sumOf { it.amount })
    /** stays the same while the list changes, so an opened group stays open */
    val key: String get() = if (entries.size == 1) first.id else "${first.date}|${first.name.lowercase()}|${first.category}"
}

/**
 * Puts repeats together: same day, name and category. Order follows the first of each.
 * Money someone owes stays on its own row, since each one is paid back separately.
 */
fun groupRepeats(list: List<Expense>): List<EntryGroup> =
    list.groupBy { if (it.owedBy.isNotBlank()) it.id else "${it.date}|${it.name.lowercase()}|${it.category}" }
        .values.map { EntryGroup(it) }

/** What had been spent by the end of each day of the budget month, from its first day through [today]. */
fun runningTotals(items: List<Expense>, today: LocalDate): List<Double> {
    val span = monthSpan(today)
    val byDay = items.inRange(span.start, today.plusDays(1)).groupBy { it.date }.mapValues { (_, l) -> l.sumOf { it.amount } }
    var sum = 0.0
    return (0 until span.dayNumber).map { i ->
        sum += byDay[span.start.plusDays(i.toLong()).toString()] ?: 0.0
        round2(sum)
    }
}
