package app.budgettracker.android.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

private fun cents(x: Double): Double = Math.round(x * 100) / 100.0

/** The budget that applies to [month] (a budget month, see [budgetMonthOf]): one set just for that month, or the usual monthly budget. */
fun baseBudgetFor(s: Settings, month: YearMonth): Double = s.monthBudgets[month.toString()] ?: s.budget

/**
 * Unspent budget carried in from the previous month, when "carry over" is on. Only what was left over
 * carries (overspending doesn't shrink next month), and only if last month had a budget and entries,
 * so a brand-new account doesn't start with a free month of budget.
 */
fun carryIn(s: Settings, items: List<Expense>, month: YearMonth): Double {
    if (!s.rollover) return 0.0
    val prev = month.minusMonths(1)
    val prevBudget = baseBudgetFor(s, prev)
    if (prevBudget <= 0) return 0.0
    val from = prev.atDay(MonthStart.day)
    val prevItems = items.inRange(from, from.plusMonths(1))
    if (prevItems.isEmpty()) return 0.0
    return cents(maxOf(0.0, prevBudget - prevItems.sumOf { it.amount }))
}

/** This month's budget plus anything carried in; 0 when there is no budget this month. */
fun effectiveBudget(s: Settings, items: List<Expense>, month: YearMonth): Double {
    val base = baseBudgetFor(s, month)
    return if (base <= 0) 0.0 else cents(base + carryIn(s, items, month))
}

// ---------- streaks and the weekly summary ----------

/** No-spend days: the current run, and how many so far this (budget) month. Only finished days count (through yesterday). */
data class Streak(val current: Int, val thisMonth: Int)

/**
 * Days with no counted spending, from the day of the first entry onward (earlier days say nothing).
 * [items] are counted spending only, so an unaccounted day still counts as a no-spend day.
 */
fun noSpendStreak(items: List<Expense>, today: LocalDate): Streak {
    if (items.isEmpty()) return Streak(0, 0)
    val first = LocalDate.parse(items.minOf { it.date })
    val spendDays = items.map { it.date }.toSet()
    var day = today.minusDays(1)
    var current = 0
    while (!day.isBefore(first) && day.toString() !in spendDays) { current++; day = day.minusDays(1) }
    val monthStart = monthStartOf(today)
    var d = if (first.isAfter(monthStart)) first else monthStart
    var inMonth = 0
    while (d.isBefore(today)) { if (d.toString() !in spendDays) inMonth++; d = d.plusDays(1) }
    return Streak(current, inMonth)
}

/** The bare minimum of an entry, kept on the phone for the weekly summary. */
data class Slim(val date: String, val amount: Double, val category: String)

data class WeekSummary(val thisWeek: Double, val lastWeek: Double, val topCategory: String?, val topAmount: Double, val noSpendDays: Int)

/** This week (Monday to [today]) against last week, with the biggest category and the no-spend days. */
fun weekSummary(entries: List<Slim>, today: LocalDate): WeekSummary {
    val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val a = weekStart.toString(); val b = today.plusDays(1).toString(); val c = weekStart.minusWeeks(1).toString()
    val thisW = entries.filter { it.date >= a && it.date < b }
    val last = entries.filter { it.date >= c && it.date < a }
    val top = thisW.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }.maxByOrNull { it.value }
    val spendDays = thisW.map { it.date }.toSet()
    var noSpend = 0
    var d = weekStart
    while (!d.isAfter(today)) { if (d.toString() !in spendDays) noSpend++; d = d.plusDays(1) }
    return WeekSummary(cents(thisW.sumOf { it.amount }), cents(last.sumOf { it.amount }), top?.key, cents(top?.value ?: 0.0), noSpend)
}

/** The next Sunday at [hour]:00 after [now] (this evening, if it is Sunday and the hour hasn't come yet). */
fun nextSunday(now: LocalDateTime, hour: Int): LocalDateTime {
    var d = now.toLocalDate()
    while (d.dayOfWeek != DayOfWeek.SUNDAY) d = d.plusDays(1)
    var at = d.atTime(hour, 0)
    if (!at.isAfter(now)) at = at.plusDays(7)
    return at
}

// ---------- currency converter ----------

/** [amount] times [rate], rounded to cents. */
fun convertAmount(amount: Double, rate: Double): Double = cents(amount * rate)

/** A rate for display: 4 decimals, without trailing zeros ("89.6234", "0.0112", "1"). */
fun rateText(rate: Double): String = String.format(java.util.Locale.US, "%.4f", rate).trimEnd('0').trimEnd('.')
