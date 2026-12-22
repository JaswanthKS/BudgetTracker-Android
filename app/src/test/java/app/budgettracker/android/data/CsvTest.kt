package app.budgettracker.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvTest {
    @Test fun amountsFromDifferentCountries() {
        val cases = mapOf(
            "\$1,234.50" to 1234.5, "1.234,50" to 1234.5, "(45.00)" to -45.0, "-45" to -45.0,
            "₹1,20,000" to 120_000.0, "1,200" to 1200.0, "12,5" to 12.5,
        )
        cases.forEach { (text, value) -> assertEquals(text, value, readAmount(text)!!, 0.0) }
        assertNull(readAmount("n/a"))
    }

    @Test fun dates() {
        assertEquals(LocalDate.of(2026, 4, 3), readDate("03/04/2026", dayFirst = true))
        assertEquals(LocalDate.of(2026, 3, 4), readDate("03/04/2026", dayFirst = false))
        val dec5 = LocalDate.of(2026, 12, 5)
        for (s in listOf("2026-12-05", "20261205", "Dec 5, 2026", "Sat, 5 December 2026", "5-Dec-26")) assertEquals(s, dec5, readDate(s, false))
        assertNull(readDate("2026-02-30", false))
        assertEquals(true, guessDayFirst(listOf("03/04/2026", "13/04/2026")))
        assertNull(guessDayFirst(listOf("03/04/2026")))
    }

    @Test fun ourOwnExportComesBackTheSameAndOnlyOnce() {
        val entries = listOf(
            Expense("1", "2026-12-01", "Rice, 5\" bag", 12.5, "Groceries", 0, note = "says \"new\"; blue", paidWith = "Cash", tags = listOf("home", "goa-trip")),
            Expense("2", "2026-12-02", "Pay", 2000.0, Categories.OTHER, 0, income = true),
            Expense("3", "2026-12-03", "Hotel", 120.45, "Travel", 0, unaccounted = true, owedBy = "Sam", settled = true),
        )
        val rows = readCsv(entriesToCsv(entries))
        val cols = guessColumns(rows.first())
        fun read(existing: List<Expense>) = csvToEntries(rows.drop(1), cols, dayFirst = false, existing = existing, learn = emptyMap())
        val first = read(emptyList())
        assertEquals(0, first.skipped)
        assertEquals(entries, first.entries.mapIndexed { i, e -> e.copy(id = "${i + 1}", createdAt = 0) })
        val again = read(first.entries)
        assertTrue(again.entries.isEmpty())
        assertEquals(3, again.duplicates)
    }

    @Test fun bankStatementsUseTheSignAndSkipBadRows() {
        val rows = readCsv("Date;Description;Amount\n12/20/2026;Coffee;-4,50\n12/21/2026;Salary;900,00\nnot a date;x;5\n")
        val r = csvToEntries(rows.drop(1), guessColumns(rows.first()), dayFirst = false, existing = emptyList(), learn = emptyMap())
        assertEquals(listOf(4.5 to false, 900.0 to true), r.entries.map { it.amount to it.income })
        assertEquals(1, r.skipped)
    }
}
