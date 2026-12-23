package app.budgettracker.android.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class UnaccountedTest {
    private val today = LocalDate.parse("2026-12-22")
    private fun e(amount: Double, date: String = "2026-12-10", owedBy: String = "", settled: Boolean = false) =
        Expense(date = date, name = "Tickets", amount = amount, category = "Other", unaccounted = true, owedBy = owedBy, settled = settled)

    @Before @After fun calendarMonths() = MonthStart.set(1)

    @Test fun quietWhenThereIsNothingToSay() {
        assertNull(unaccountedGlance(emptyList(), today))
        assertNull(unaccountedGlance(listOf(e(20.0, "2026-11-30"), e(30.0, "2026-11-30", "Sam", settled = true)), today))
    }

    @Test fun thisMonthWithNobodyOwing() {
        val g = unaccountedGlance(listOf(e(20.0), e(5.5), e(99.0, "2026-11-30")), today)!!
        assertEquals(25.5, g.spent, 0.0)
        assertEquals("Not in your budget", g.line)
    }

    @Test fun moneyOwedFromBeforeStillShows() {
        val g = unaccountedGlance(listOf(e(68.0, "2026-10-02", "Sam")), today)!!
        assertEquals(0.0, g.spent, 0.0)
        assertEquals(68.0, g.owed, 0.0)
        assertEquals(listOf("Sam"), g.owers)
        assertTrue(g.owedEarlier)
    }

    @Test fun samePersonIsCountedOnce() {
        val g = unaccountedGlance(listOf(e(10.0, owedBy = "Sam"), e(10.0, owedBy = "sam "), e(5.0, owedBy = "Ana")), today)!!
        assertEquals(2, g.owers.size)
        assertEquals(25.0, g.owed, 0.0)
        assertFalse(g.owedEarlier)
    }

    @Test fun followsAPaydayMonth() {
        MonthStart.set(20)
        assertNull(unaccountedGlance(listOf(e(20.0, "2026-12-19")), today))
        assertEquals(20.0, unaccountedGlance(listOf(e(20.0, "2026-12-20")), today)!!.spent, 0.0)
    }
}
