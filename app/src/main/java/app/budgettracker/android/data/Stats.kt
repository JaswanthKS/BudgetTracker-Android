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

fun money(x: Double): String = CurrencyPref.current.format(x)
/** Drops cents once numbers get big, so tiles stay readable. */
fun moneyShort(x: Double): String = if (x >= 1000) CurrencyPref.current.formatWhole(x) else CurrencyPref.current.format(x)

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
    val perDay: Double, val daysLeft: Int,
    /** Expected month-end total, or null while there is too little data to say (first days of the month). */
    val projected: Double?,
)

/** Rent, phone, wifi and other once-a-month bills: they happen once, so they must not be multiplied by the days left. */
private fun Expense.isFixed(): Boolean = id.startsWith("rec-") || category == "Bills & rent"

/** Days of data needed before the month-end estimate is shown. */
private const val MIN_DAYS_FOR_PACE = 5

/**
 * Month-end estimate = fixed bills (counted once, plus recurring bills still to come this month)
 * + everyday spending extrapolated at its daily pace.
 */
fun budgetStatus(items: List<Expense>, budget: Double, today: LocalDate, recurring: List<Recurring> = emptyList()): BudgetStatus? {
    if (budget <= 0) return null
    val ms = today.withDayOfMonth(1)
    val month = items.inRange(ms, today.plusDays(1))
    val spent = month.sumOf { it.amount }
    val dim = today.lengthOfMonth()
    val daysLeft = dim - today.dayOfMonth + 1
    val left = budget - spent

    val fixedSoFar = month.filter { it.isFixed() }.sumOf { it.amount }
    val everydaySoFar = spent - fixedSoFar
    val thisMonth = java.time.YearMonth.from(today)
    val fixedToCome = recurring.filter { java.time.YearMonth.parse(it.lastAdded).isBefore(thisMonth) }.sumOf { it.amount }
    val projected = if (today.dayOfMonth < MIN_DAYS_FOR_PACE) null
    else fixedSoFar + fixedToCome + everydaySoFar / today.dayOfMonth * dim

    return BudgetStatus(budget, spent, left, maxOf(0.0, left) / daysLeft, daysLeft, projected)
}
