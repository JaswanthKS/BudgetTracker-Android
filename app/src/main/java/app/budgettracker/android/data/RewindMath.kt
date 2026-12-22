package app.budgettracker.android.data

import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/** What the Rewind screen shows for one month or year. */
class RewindData(
    val count: Int,
    val total: Double,
    val change: Int?,
    val prevName: String,
    val stats: List<Pair<String, String>>,
    val cats: List<Pair<String, Double>>,
    val bars: List<Double>?,
)

fun monthName(m: Int) = Month.of(m).getDisplayName(TextStyle.FULL, Locale.US)

/**
 * [month] 1..12 is the budget month that starts in that calendar month, so with a payday set it runs payday to payday
 * like the rest of the app. 0 is the whole calendar year, split into calendar months so the parts add up to the year.
 */
fun buildRewind(items: List<Expense>, year: Int, month: Int, today: LocalDate): RewindData {
    val yearMode = month == 0
    val start = if (yearMode) LocalDate.of(year, 1, 1) else LocalDate.of(year, month, MonthStart.day)
    val after = if (yearMode) start.plusYears(1) else start.plusMonths(1)
    val end = after.minusDays(1)
    val list = items.inRange(start, after)
    val total = list.sumOf { it.amount }

    val last = if (end.isAfter(today)) today else end
    val days = if (last.isBefore(start)) 0 else ChronoUnit.DAYS.between(start, last).toInt() + 1
    val noSpend = (days - list.map { it.date }.distinct().size).coerceAtLeast(0)

    var change: Int? = null
    var prevName = ""
    if (!yearMode) {
        val prev = start.minusMonths(1)
        val prevTotal = items.sumRange(prev, start)
        if (prevTotal > 0.005) change = ((total - prevTotal) / prevTotal * 100).roundToInt()
        prevName = if (MonthStart.day == 1) monthName(prev.monthValue) else "the month before"
    }

    val cats = list.groupBy { it.category }.map { (c, v) -> c to v.sumOf { it.amount } }.sortedByDescending { it.second }
    val topCat = cats.firstOrNull()?.first ?: "-"
    val biggest = list.maxByOrNull { it.amount }
    val biggestText = if (biggest != null) "${money(biggest.amount)} ${biggest.name}" else "-"

    val stats: List<Pair<String, String>>
    var bars: List<Double>? = null
    if (yearMode) {
        val totals = (1..12).map { m -> list.filter { it.date.substring(5, 7).toIntOrNull() == m }.sumOf { it.amount } }
        bars = totals
        val monthsElapsed = if (year == today.year) today.monthValue else 12
        val spending = totals.withIndex().filter { it.value > 0.005 }
        val priciest = spending.maxByOrNull { it.value }
        val cheapest = spending.minByOrNull { it.value }
        stats = listOf(
            "Average month" to money(if (monthsElapsed > 0) total / monthsElapsed else 0.0),
            "Priciest month" to (priciest?.let { monthName(it.index + 1) + " (" + money(it.value) + ")" } ?: "-"),
            "Cheapest month" to (cheapest?.let { monthName(it.index + 1) + " (" + money(it.value) + ")" } ?: "-"),
            "Top category" to topCat,
            "Biggest buy" to biggestText,
            "No-spend days" to "$noSpend",
        )
    } else {
        val often = list.groupBy { it.name.trim().lowercase() }.filter { it.value.size >= 2 }.maxByOrNull { it.value.size }
        val busiest = list.groupBy { LocalDate.parse(it.date).dayOfWeek }
            .mapValues { e -> e.value.sumOf { it.amount } }.maxByOrNull { it.value }
        stats = listOf(
            "Top category" to topCat,
            "Biggest buy" to biggestText,
            "Per day" to money(if (days > 0) total / days else 0.0),
            "No-spend days" to "$noSpend",
            "Most often" to (often?.let { it.value.first().name + " (${it.value.size}x)" } ?: "-"),
            "Busiest day" to (busiest?.key?.getDisplayName(TextStyle.FULL, Locale.US) ?: "-"),
        )
    }
    return RewindData(list.size, total, change, prevName, stats, cats, bars)
}

/** "December", "December 2025", or "Nov 25 – Dec 24" with a payday set; the year shows when it isn't this one. */
fun rewindLabel(year: Int, month: Int, today: LocalDate): String {
    if (month == 0) return "$year"
    val tail = if (year != budgetMonthOf(today).year) " $year" else ""
    return if (MonthStart.day == 1) monthName(month) + tail
    else Period.MONTH.longLabel(LocalDate.of(year, month, MonthStart.day)) + if (tail.isEmpty()) "" else " ($year)"
}
