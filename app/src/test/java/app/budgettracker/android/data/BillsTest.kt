package app.budgettracker.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BillsTest {
    private fun day(s: String) = LocalDate.parse(s)
    private fun bill(every: Every, first: String) = Recurring.create("b", "Rent", 100.0, every, day(first), false)
    private fun due(r: Recurring, until: String) = r.dueThrough(day(until)).map { it.toString() }

    @Test fun billsAtTheEndOfTheMonthNeverDrift() {
        assertEquals(listOf("2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30"), due(bill(Every.MONTH, "2026-01-31"), "2026-04-30"))
        assertEquals(
            listOf("2024-02-29", "2025-02-28", "2026-02-28", "2027-02-28", "2028-02-29"),
            due(bill(Every.YEAR, "2024-02-29"), "2028-03-01"),
        )
        assertEquals(listOf("2026-11-30", "2027-02-28", "2027-05-30"), due(bill(Every.QUARTER, "2026-11-30"), "2027-06-01"))
    }

    @Test fun weeklyRhythmsCountFromTheFirstCharge() {
        assertEquals(listOf("2026-12-04", "2026-12-18"), due(bill(Every.TWO_WEEKS, "2026-12-04"), "2026-12-31"))
        assertEquals(emptyList<String>(), due(bill(Every.WEEK, "2026-12-25"), "2026-12-24"))
    }

    @Test fun twoPhonesAddTheSameChargeAndNeverTwice() {
        for (every in Every.entries) {
            val r = bill(every, "2026-10-05")
            val (charges, after) = dueCharges(r, day("2026-12-22"), emptyMap())
            assertTrue(charges.isNotEmpty())
            assertEquals(charges, dueCharges(r, day("2026-12-22"), emptyMap()).first)
            assertEquals(charges.size, charges.map { it.id }.distinct().size)
            assertTrue(dueCharges(after, day("2026-12-22"), emptyMap()).first.isEmpty())
        }
    }

    @Test fun cardReminders() {
        assertEquals("Amex bill is due tomorrow", cardDueText("Amex", 31, day("2026-04-29")))
        assertEquals("Amex bill is due today", cardDueText("Amex", 31, day("2026-04-30")))
        assertEquals("Amex bill is due in 3 days", cardDueText("Amex", 2, day("2026-12-30")))
        assertNull(cardDueText("Amex", 15, day("2026-12-22")))
    }

    @Test fun splitPartsAlwaysAddUpToTheTotal() {
        var n = 0
        val whole = Expense(id = "e", date = "2026-12-20", name = "Costco", amount = 100.0, category = "Groceries", createdAt = 1000, note = "card")
        val parts = listOf(SplitPart("Shirt", 33.33, "Shopping"), SplitPart("", 33.33, "Groceries", owedBy = "Sam"))
        val out = splitExpense(whole, parts) { "id-${n++}" }
        assertEquals(listOf(33.34, 33.33, 33.33), out.map { it.amount })
        assertEquals("e", out.first().id)
        assertEquals(1, out.map { it.split }.distinct().size)
        assertEquals(listOf(false, false, true), out.map { it.unaccounted })
        assertTrue(out.all { it.date == whole.date && it.note == whole.note })
        assertFalse(canSplit(50.0, listOf(SplitPart("All of it", 50.0, "Shopping"))))
        assertFalse(canSplit(50.0, listOf(SplitPart("Nothing", 0.0, "Shopping"))))
    }
}
