package app.budgettracker.android.data

import java.time.YearMonth

private fun cents(x: Double): Double = Math.round(x * 100) / 100.0

/** The budget that applies to [month]: one set just for that month, or the usual monthly budget. */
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
    val key = prev.toString()
    val prevItems = items.filter { it.date.startsWith(key) }
    if (prevItems.isEmpty()) return 0.0
    return cents(maxOf(0.0, prevBudget - prevItems.sumOf { it.amount }))
}

/** This month's budget plus anything carried in; 0 when there is no budget this month. */
fun effectiveBudget(s: Settings, items: List<Expense>, month: YearMonth): Double {
    val base = baseBudgetFor(s, month)
    return if (base <= 0) 0.0 else cents(base + carryIn(s, items, month))
}
