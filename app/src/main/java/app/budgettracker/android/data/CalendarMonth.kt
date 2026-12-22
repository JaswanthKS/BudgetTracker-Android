package app.budgettracker.android.data

import java.time.LocalDate
import java.time.YearMonth

/** One day in the calendar. */
data class CalendarDay(
    val date: LocalDate, val total: Double,
    /** a finished day with nothing spent, on or after the first entry ever */
    val noSpend: Boolean,
    /** how it compares with the month's biggest day, 0..1; drives the color */
    val heat: Float,
    /** names of bills still to come on this day */
    val bills: List<String>,
)

data class CalendarMonth(
    val month: YearMonth,
    /** empty boxes before the 1st; weeks start on Monday, like everywhere else in the app */
    val lead: Int,
    val days: List<CalendarDay>, val total: Double, val noSpendDays: Int,
)

/** A plain calendar month (not the budget month), so it always matches a wall calendar. [items] are counted spending only. */
fun calendarMonth(items: List<Expense>, recurring: List<Recurring>, month: YearMonth, today: LocalDate): CalendarMonth {
    val key = month.toString()
    val byDay = items.filter { it.date.startsWith(key) }.groupBy { it.date }.mapValues { (_, l) -> round2(l.sumOf { it.amount }) }
    val first = items.minOfOrNull { it.date }
    val max = byDay.values.maxOrNull() ?: 0.0
    val end = month.atEndOfMonth()
    val bills = if (end.isBefore(today)) emptyMap()
        else recurring.flatMap { r -> r.dueThrough(end).map { it to r.name } }.groupBy({ it.first }, { it.second })
    val days = (1..month.lengthOfMonth()).map { n ->
        val d = month.atDay(n)
        val spent = byDay[d.toString()] ?: 0.0
        CalendarDay(
            d, spent,
            noSpend = d.toString() !in byDay && d.isBefore(today) && first != null && d.toString() >= first,
            // square root, so one rent day doesn't wash out every normal day
            heat = if (max <= 0 || spent <= 0) 0f else kotlin.math.sqrt(spent / max).toFloat(),
            bills = bills[d].orEmpty(),
        )
    }
    return CalendarMonth(month, month.atDay(1).dayOfWeek.value - 1, days, round2(byDay.values.sum()), days.count { it.noSpend })
}

/** An amount that fits in a small calendar box: 4.50 -> "5", 46 -> "46", 1250 -> "1.3k", 150000 -> "150k". */
fun tinyAmount(x: Double): String = when {
    x <= 0 -> ""
    x < 1 -> "<1"
    x < 999.5 -> Math.round(x).toString()
    x < 9_950 -> String.format(java.util.Locale.US, "%.1fk", x / 1000).replace(".0k", "k")
    x < 999_500 -> "${Math.round(x / 1000)}k"
    else -> String.format(java.util.Locale.US, "%.1fM", x / 1_000_000).replace(".0M", "M")
}
