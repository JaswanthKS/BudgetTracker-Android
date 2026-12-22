package app.budgettracker.android.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BudgetMathTest {
    private fun day(s: String) = LocalDate.parse(s)
    private fun spent(date: String, amount: Double, category: String = "Shopping") =
        Expense(id = "$date-$amount", date = date, name = "x", amount = amount, category = category, createdAt = 0)
    private val dec = YearMonth.of(2026, 12)

    @Before @After fun calendarMonths() = MonthStart.set(1)

    @Test fun onlyLeftoverMoneyCarriesOver() {
        val on = Settings(budget = 500.0, rollover = true)
        assertEquals(600.0, effectiveBudget(on, listOf(spent("2026-11-10", 400.0)), dec), 0.0)
        assertEquals(500.0, effectiveBudget(on, listOf(spent("2026-11-10", 700.0)), dec), 0.0)
        assertEquals(500.0, effectiveBudget(on, emptyList(), dec), 0.0)
        assertEquals(500.0, effectiveBudget(on.copy(rollover = false), listOf(spent("2026-11-10", 400.0)), dec), 0.0)
        assertEquals(900.0, effectiveBudget(on.copy(monthBudgets = mapOf("2026-12" to 800.0)), listOf(spent("2026-11-10", 400.0)), dec), 0.0)
    }

    @Test fun aMonthCanStartOnPayday() {
        MonthStart.set(25)
        assertEquals(YearMonth.of(2026, 11), budgetMonthOf(day("2026-12-22")))
        assertEquals(dec, budgetMonthOf(day("2026-12-25")))
        val span = monthSpan(day("2026-12-22"))
        assertEquals(day("2026-11-25"), span.start)
        assertEquals(day("2026-12-25"), span.end)
        assertEquals(3, span.daysLeft)
        // the 24th still belongs to the month before
        val s = Settings(budget = 500.0, rollover = true)
        assertEquals(600.0, effectiveBudget(s, listOf(spent("2026-11-24", 50.0), spent("2026-12-24", 400.0)), dec), 0.0)
    }

    @Test fun monthEndEstimateCountsBillsOnce() {
        val items = listOf(spent("2026-12-01", 1000.0, "Bills & rent"), spent("2026-12-05", 100.0))
        val phone = Recurring("p", "Phone", 50.0, 20, "2026-11")
        val b = budgetStatus(items, 2000.0, day("2026-12-10"), listOf(phone))!!
        assertEquals(1100.0, b.spent, 0.001)
        assertEquals(900.0, b.left, 0.001)
        assertEquals(22, b.daysLeft)
        // 1000 rent + 50 phone still to come + 100 over 10 days carried on for 31
        assertEquals(1360.0, b.projected!!, 0.001)
        assertNull(budgetStatus(items, 2000.0, day("2026-12-04"))!!.projected)
        assertNull(budgetStatus(items, 0.0, day("2026-12-10")))
    }

    @Test fun limitsOnlyCountThisMonth() {
        val items = listOf(spent("2026-11-30", 90.0, "Transport"), spent("2026-12-02", 40.0, "Transport"))
        assertEquals(40.0, limitStatuses(items, mapOf("Transport" to 80.0), day("2026-12-22")).single().spent, 0.0)
    }

    @Test fun noSpendDays() {
        assertEquals(Streak(2, 5), noSpendStreak(listOf(spent("2026-12-01", 1.0), spent("2026-12-05", 1.0)), day("2026-12-08")))
        assertEquals(Streak(0, 0), noSpendStreak(emptyList(), day("2026-12-08")))
    }

    @Test fun weeksStartOnMonday() {
        val e = listOf(Slim("2026-12-20", 7.0, "A"), Slim("2026-12-21", 5.0, "A"), Slim("2026-12-22", 9.5, "B"))
        assertEquals(WeekSummary(14.5, 7.0, "B", 9.5, 0), weekSummary(e, day("2026-12-22")))
    }
}
