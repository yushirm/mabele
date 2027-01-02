package com.danilkinkin.buckwheat.bills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate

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

    @Test
    fun remembersWhatItCostBefore() {
        val old = bill(HowOften.MONTH, day(1, 31))
        fun cost(amount: Int) = old.copy(amount = BigDecimal(amount))

        val up = cost(120).after(old, day(2, 5))
        assertEquals(Bill.Was(BigDecimal(100), until = day(2, 5)), up.was)
        assertEquals(listOf(up), readBills(writeBills(listOf(up))))

        // A new name or day doesn't change that
        assertEquals(up.was, up.copy(name = "Flat", was = null).after(up, day(3, 1)).was)
        // A typo that's put right the same day
        assertEquals(Bill.Was(BigDecimal(100), day(2, 5)), cost(130).after(up, day(2, 5)).was)
        assertNull(cost(100).after(up, day(2, 5)).was)
        // And later it's a new change
        assertEquals(Bill.Was(BigDecimal(120), day(6, 1)), cost(130).after(up, day(6, 1)).was)
        // A year and a month can't be compared
        assertNull(cost(1000).copy(howOften = HowOften.YEAR).after(up, day(6, 1)).was)
    }

    @Test
    fun instalmentsStop() {
        val phone = bill(HowOften.MONTH, day(1, 31)).copy(times = 3)

        assertEquals(listOf(day(1, 31), day(2, 28), day(3, 31)), phone.between(day(1, 1), day(12, 31)))
        assertEquals(day(3, 31), phone.next(day(3, 1)))
        assertEquals(null, phone.next(day(4, 1)))
        assertEquals(listOf(3, 2, 1, 0), listOf(day(1, 1), day(2, 1), day(3, 31), day(4, 1)).map { phone.timesLeft(it) })
        // Everything else goes on
        assertEquals(null, bill(HowOften.MONTH, day(1, 31)).timesLeft(day(1, 1)))

        assertEquals(listOf(phone), readBills(writeBills(listOf(phone))))
    }

    private fun row(type: TransactionType, amount: Int, date: LocalDate) = Transaction(type, BigDecimal(amount), date.toDate())

    /** 3000 for 30 days with a bill of 600 on the 20th. It's 80 a day either way. */
    @Test
    fun comesOffOnTheDayIfYouLike() {
        val bill = listOf(row(TransactionType.BILL, 600, day(1, 20)))
        // 600 was taken off at the start, and 80 was spent on every day before
        fun left(date: Int) = BigDecimal(3000 - 600 - 80 * (date - 1))
        fun shown(date: Int, onTheDay: Boolean) = leftToShow(left(date), bill, day(1, date), onTheDay)

        assertEquals(BigDecimal(2400), shown(1, onTheDay = false))
        assertEquals(BigDecimal(3000), shown(1, onTheDay = true))
        // The evening before, and the day itself
        assertEquals(BigDecimal(1560), shown(19, onTheDay = true))
        assertEquals(BigDecimal(880), shown(20, onTheDay = true))
        assertEquals(BigDecimal(880), shown(20, onTheDay = false))
        assertEquals(BigDecimal(800), shown(21, onTheDay = true))
    }

    @Test
    fun onlyBillsComeOffOnTheDay() {
        val rows = listOf(
            row(TransactionType.BILL, 100, day(1, 9)), row(TransactionType.BILL, 200, day(1, 10)),
            row(TransactionType.BILL, 300, day(1, 11)), row(TransactionType.BILL, 50, day(1, 30)),
            row(TransactionType.KEPT, 400, day(1, 11)),
        )

        assertEquals(BigDecimal(350), rows.stillToGoOff(day(1, 10)))
    }
}
