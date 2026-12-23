package app.budgettracker.android.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class EntryGroupsTest {
    private var n = 0
    private fun e(name: String, amount: Double, date: String = "2026-12-22", owedBy: String = "") =
        Expense(id = "id${n++}", date = date, name = name, amount = amount, category = "Laundry", createdAt = 0, owedBy = owedBy)

    @Before @After fun calendarMonths() = MonthStart.set(1)

    @Test fun repeatsOnOneDayBecomeOneRow() {
        val g = groupRepeats(listOf(e("Dryer", 2.5), e("Washing", 3.25), e("dryer", 2.5), e("Dryer", 2.5, "2026-12-21")))
        assertEquals(listOf("Dryer", "Washing", "Dryer"), g.map { it.first.name })
        assertEquals(listOf(2, 1, 1), g.map { it.entries.size })
        assertEquals(5.0, g[0].total, 0.0)
        assertEquals(3, g.map { it.key }.toSet().size)
    }

    @Test fun moneyOwedStaysSeparate() {
        assertEquals(2, groupRepeats(listOf(e("Taxi", 10.0, owedBy = "A"), e("Taxi", 10.0, owedBy = "B"))).size)
    }

    @Test fun totalsRunThroughToday() {
        val items = listOf(e("a", 10.0, "2026-12-01"), e("b", 5.5, "2026-12-03"), e("later", 99.0, "2026-12-09"), e("before", 99.0, "2026-11-30"))
        assertEquals(listOf(10.0, 10.0, 15.5, 15.5), runningTotals(items, LocalDate.parse("2026-12-04")))
    }

    @Test fun totalsFollowAPaydayMonth() {
        MonthStart.set(25)
        val items = listOf(e("old", 99.0, "2026-12-24"), e("new", 7.0, "2026-12-25"))
        assertEquals(listOf(7.0, 7.0), runningTotals(items, LocalDate.parse("2026-12-26")))
    }
}
