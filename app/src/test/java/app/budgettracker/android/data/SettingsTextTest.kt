package app.budgettracker.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsTextTest {
    @Test fun amountsKeepTheirCents() {
        assertEquals("2400", amountText(2400.0))
        assertEquals("850.50", amountText(850.5))
        listOf(1.0, 850.5, 2400.0, 19.99).forEach { assertEquals(it, typedAmount(amountText(it))!!, 0.0) }
    }

    @Test fun onlyRealAmountsAreRead() {
        assertEquals(2400.0, typedAmount(" 2,400 ")!!, 0.0)
        assertEquals(100000.0, typedAmount("1,00,000")!!, 0.0)
        listOf("1,5", "", "0", "-5", "abc", "0.001", "NaN", "Infinity", "1.2.3").forEach { assertNull(it, typedAmount(it)) }
    }

    @Test fun movingStopsAtTheEnds() {
        val l = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), l.moved("b", up = true))
        assertEquals(listOf("a", "c", "b"), l.moved("b", up = false))
        assertEquals(l, l.moved("a", up = true))
        assertEquals(l, l.moved("c", up = false))
        assertEquals(l, l.moved("z", up = true))
    }
}
