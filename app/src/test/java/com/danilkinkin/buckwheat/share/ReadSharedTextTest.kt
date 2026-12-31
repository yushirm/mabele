package com.danilkinkin.buckwheat.share

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// Every message here is made up
@RunWith(RobolectricTestRunner::class)
class ReadSharedTextTest {
    private fun read(text: String) = readAmount(text)?.toPlainString()

    @Test
    fun takesWhatWasPaidAndNotWhatIsLeft() {
        assertEquals("45.00", read("R45.00 paid @ Corner Shop from card a/c..1234. Avail R1,234.56. 31Dec 12:30"))
        assertEquals("45.00", read("Available balance: R1 234.56. You spent R45.00 on 2026-12-31 at 12:30"))
        assertEquals("1250.50", read("Purchase of ZAR 1,250.50 at Hardware Store, card ending 1234"))
        assertEquals("80.00", read("Card *1234: R 80.00 at Cafe, limit R5000"))
    }

    @Test
    fun readsAmountsHoweverTheyAreWritten() {
        assertEquals("1234.56", read("R1 234,56"))
        assertEquals("1234.56", read("€1.234,56"))
        assertEquals("1234567.89", read("R1,234,567.89"))
        assertEquals("1234", read("R1,234"))
        assertEquals("45.5", read("R45.5"))
        assertEquals("12.30", read("12,30 € Bakery"))
        assertEquals("99", read("US$99 for a year"))
        assertEquals("45.00", read("-R45.00 Corner Shop"))
        assertEquals("45.00", read("You paid R45.00."))
    }

    @Test
    fun otherNumbersAreNotAmounts() {
        assertEquals("45.00", read("31/12/2026 12:30 Order 98765 total 45.00"))
        assertEquals("60", read("Pizza 60"))
        assertEquals("45.00", read("BAR 77 on 31.12.2026, 10% tip, 45.00"))
        assertEquals("25", read("Lunch at KFC 123 cost R25"))
    }

    @Test
    fun nothingWhenItIsNotClear() {
        assertEquals(null, read("See you at 12:30"))
        assertEquals(null, read("Table 4 for 6 people"))
        assertEquals(null, read("Balance R500.00"))
        assertEquals(null, read("R0.00"))
        assertEquals(null, read(""))
    }

    @Test
    fun findsATagThatIsUsedAlready() {
        val tags = listOf("Shop", "Corner Shop", "Tea", "")

        assertEquals("Corner Shop", findTag("R45.00 at CORNER SHOP Durban", tags))
        assertEquals("Shop", findTag("The shop, R20", tags))
        assertEquals(null, findTag("Steak R90", tags))
    }
}
