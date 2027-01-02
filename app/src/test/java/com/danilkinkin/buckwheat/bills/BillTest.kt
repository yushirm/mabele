package com.danilkinkin.buckwheat.bills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class BillTest {
    private fun day(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun bill(howOften: HowOften, first: LocalDate) = Bill("Rent", BigDecimal(100), first, howOften)

    @Test
    fun goesOffOnItsDays() {
        // Short months move it, and the next one moves it back
        assertEquals(
            listOf(day(2, 28), day(3, 31), day(4, 30)),
            bill(HowOften.MONTH, day(1, 31)).between(day(2, 1), day(4, 30)),
        )
        assertEquals(
            listOf(day(1, 8), day(1, 15)),
            bill(HowOften.WEEK, day(1, 1)).between(day(1, 2), day(1, 15)),
        )
        assertEquals(listOf(day(5, 3)), bill(HowOften.YEAR, LocalDate.of(2020, 5, 3)).between(day(1, 1), day(12, 31)))
        assertEquals(listOf(day(1, 5)), bill(HowOften.ONCE, day(1, 5)).between(day(1, 5), day(1, 5)))
        assertEquals(emptyList<LocalDate>(), bill(HowOften.MONTH, day(6, 1)).between(day(1, 1), day(5, 31)))
    }

    @Test
    fun knowsTheNextTime() {
        assertEquals(day(2, 28), bill(HowOften.MONTH, day(1, 31)).next(day(2, 1)))
        assertEquals(day(1, 31), bill(HowOften.MONTH, day(1, 31)).next(day(1, 31)))
        assertNull(bill(HowOften.ONCE, day(1, 5)).next(day(1, 6)))
    }

    @Test
    fun isStoredAsText() {
        val bills = listOf(
            bill(HowOften.MONTH, day(1, 31)),
            Bill("Mom's \"gift\"", BigDecimal("49.50"), day(3, 1), HowOften.ONCE),
        )

        assertEquals(bills, readBills(writeBills(bills)))
        assertEquals(emptyList<Bill>(), readBills(null))
        assertNull(writeBills(emptyList()))
        assertThrows(Exception::class.java) { readBills(writeBills(bills)!!.replace("MONTH", "SOMETIMES")) }
    }

    @Test
    fun addsUpToAMonth() {
        // (100 * 12 + 100 * 52 + 100) / 12 is 541.67, and the one that goes off once isn't in it
        assertEquals(BigDecimal(542), HowOften.entries.map { bill(it, day(1, 1)) }.perMonth())
        assertEquals(0, emptyList<Bill>().perMonth().signum())
    }
}
