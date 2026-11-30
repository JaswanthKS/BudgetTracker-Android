package app.budgettracker.android.data

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

enum class Period(val label: String, val bars: Int) {
    DAY("Day", 14), WEEK("Week", 12), MONTH("Month", 12), YEAR("Year", 5);

    /** Weeks start on Monday. */
    fun start(d: LocalDate): LocalDate = when (this) {
        DAY -> d
        WEEK -> d.minusDays((d.dayOfWeek.value - 1).toLong())
        MONTH -> d.withDayOfMonth(1)
        YEAR -> d.withDayOfYear(1)
    }

    fun step(d: LocalDate, k: Long): LocalDate = when (this) {
        DAY -> d.plusDays(k)
        WEEK -> d.plusWeeks(k)
        MONTH -> d.withDayOfMonth(1).plusMonths(k)
        YEAR -> d.withDayOfYear(1).plusYears(k)
    }

    fun shortLabel(d: LocalDate): String = when (this) {
        DAY -> d.dayOfMonth.toString()
        WEEK -> "${d.monthValue}/${d.dayOfMonth}"
        MONTH -> d.month.getDisplayName(TextStyle.SHORT, Locale.US)
        YEAR -> d.year.toString()
    }

    fun longLabel(d: LocalDate): String = when (this) {
        DAY -> d.format(DAY_FMT)
        WEEK -> {
            val e = d.plusDays(6)
            d.format(MD_FMT) + " – " + if (e.month != d.month) e.format(MD_FMT) else e.dayOfMonth.toString()
        }
        MONTH -> d.format(MONTH_FMT)
        YEAR -> d.year.toString()
    }
}

private val DAY_FMT = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
private val MD_FMT = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val MONTH_FMT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
val DAY_HEADER_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.US)

/** Expenses with from <= date < until */
fun List<Expense>.inRange(from: LocalDate, until: LocalDate): List<Expense> {
    val a = from.toString(); val b = until.toString()
    return filter { it.date >= a && it.date < b }
}

fun List<Expense>.sumRange(from: LocalDate, until: LocalDate): Double = inRange(from, until).sumOf { it.amount }

private val CURRENCY = NumberFormat.getCurrencyInstance(Locale.US)
private val CURRENCY0 = NumberFormat.getCurrencyInstance(Locale.US).apply { maximumFractionDigits = 0 }

fun money(x: Double): String = CURRENCY.format(x)
/** Drops cents once numbers get big, so tiles stay readable. */
fun moneyShort(x: Double): String = if (x >= 1000) CURRENCY0.format(x) else CURRENCY.format(x)

/** A headline figure compared with the same stretch of the previous period. */
data class Figure(val label: String, val value: Double, val previous: Double, val versus: String)

fun headlineFigures(items: List<Expense>, today: LocalDate): List<Figure> {
    val tomorrow = today.plusDays(1)
    val ws = Period.WEEK.start(today)
    val ms = today.withDayOfMonth(1)
    val prevMonth = ms.minusMonths(1)
    val prevMonthCut = prevMonth.plusDays(minOf(today.dayOfMonth, prevMonth.lengthOfMonth()).toLong())
    val ys = today.withDayOfYear(1)
    return listOf(
        Figure("Today", items.sumRange(today, tomorrow), items.sumRange(today.minusDays(1), today), "yesterday"),
        Figure("This week", items.sumRange(ws, tomorrow), items.sumRange(ws.minusWeeks(1), tomorrow.minusWeeks(1)), "last week so far"),
        Figure("This month", items.sumRange(ms, tomorrow), items.sumRange(prevMonth, prevMonthCut), "last month so far"),
        Figure("This year", items.sumRange(ys, tomorrow), items.sumRange(ys.minusYears(1), tomorrow.minusYears(1)), "last year so far"),
    )
}

/** One category's spending this month against its limit. */
data class LimitStatus(val category: String, val spent: Double, val limit: Double) {
    val fraction: Double get() = spent / limit
}

fun limitStatuses(items: List<Expense>, limits: Map<String, Double>, today: LocalDate): List<LimitStatus> {
    if (limits.isEmpty()) return emptyList()
    val month = items.inRange(today.withDayOfMonth(1), today.plusDays(1))
    return limits.map { (cat, lim) -> LimitStatus(cat, month.filter { it.category == cat }.sumOf { it.amount }, lim) }
        .sortedByDescending { it.fraction }
}

data class BudgetStatus(
    val budget: Double, val spent: Double, val left: Double,
    val perDay: Double, val daysLeft: Int, val projected: Double,
)

fun budgetStatus(items: List<Expense>, budget: Double, today: LocalDate): BudgetStatus? {
    if (budget <= 0) return null
    val ms = today.withDayOfMonth(1)
    val spent = items.sumRange(ms, today.plusDays(1))
    val dim = today.lengthOfMonth()
    val daysLeft = dim - today.dayOfMonth + 1
    val left = budget - spent
    return BudgetStatus(budget, spent, left, maxOf(0.0, left) / daysLeft, daysLeft, spent / today.dayOfMonth * dim)
}
