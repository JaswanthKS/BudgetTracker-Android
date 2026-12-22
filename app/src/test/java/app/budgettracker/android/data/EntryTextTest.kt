package app.budgettracker.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class EntryTextTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val amex = PayMethod("p1", "Amex", PayKind.CREDIT, 1)
    private val methods = listOf(amex) + PaidWith.builtIn
    private fun parse(s: String, presets: List<Preset> = emptyList(), learn: Map<String, String> = emptyMap()) =
        parseEntry(s, presets, learn, methods, today)

    @Test fun severalItemsAtOnce() {
        val r = parse("path 3.25, washing 5, \$12 lunch")
        assertEquals(listOf("PATH", "Washing", "Lunch"), r.map { it.name })
        assertEquals(listOf(3.25, 5.0, 12.0), r.map { it.amount })
        assertEquals(listOf("Transport", "Laundry", "Food & drinks"), r.map { it.category })
    }

    @Test fun paymentDayAndTags() {
        val r = parse("uber 20 amex yesterday").single()
        assertEquals("Uber", r.name)
        assertEquals("Amex", r.paidWith)
        assertEquals(today.minusDays(1), r.date)
        assertEquals("Cash", parse("coffee 4 cash").single().paidWith)
        assertEquals(listOf("goa"), parse("hotel 120 #goa").single().tags)
    }

    @Test fun everydayWordsStayInTheName() {
        val petty = parse("petty cash 20").single()
        assertEquals("Petty Cash", petty.name)
        assertEquals("", petty.paidWith)
        val paper = parse("usa today 5").single()
        assertEquals("USA Today", paper.name)
        assertNull(paper.date)
    }

    @Test fun oneTapPricesAndMissingAmounts() {
        assertEquals(2.9, parse("bus fare", listOf(Preset("Bus fare", 2.9))).single().amount, 0.0)
        assertFalse(parse("coffee").single().ok)
        assertFalse(parse("coffee 0").single().ok)
    }

    @Test fun categories() {
        assertEquals("Food & drinks", parse("uber eats 15").single().category)
        assertEquals("Transport", parse("uber 15").single().category)
        assertEquals("Travel", parse("uber 15", learn = mapOf("uber" to "Travel")).single().category)
    }

    @Test fun speech() {
        assertEquals("coffee 4.50, taxi 20 yesterday", spokenToEntry("coffee 4 dollars 50 and taxi twenty yesterday", methods))
        assertEquals("rent 1250", spokenToEntry("rent 1,250 dollars", methods))
    }
}
