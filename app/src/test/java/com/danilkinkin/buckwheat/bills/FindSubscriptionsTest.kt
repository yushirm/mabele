package com.danilkinkin.buckwheat.bills

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class FindSubscriptionsTest {
    private val today = LocalDate.of(2027, 4, 10)

    private fun day(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun spends(tag: String, amount: String, vararg days: LocalDate) =
        days.map { Transaction(TransactionType.SPENT, amount.toBigDecimal(), it.atTime(9, 0).toDate(), tag) }

    private fun find(spends: List<Transaction>, bills: List<Bill> = emptyList()) = findSubscriptions(spends, bills, today)

    @Test
    fun theSameAmountThreeMonthsInARow() {
        val netflix = spends("Netflix", "199.00", day(1, 30), day(3, 1), day(3, 30))
        // The same month twice, so not once a month
        assertEquals(emptyList<Bill>(), find(netflix))

        // The weekend moved one of them
        assertEquals(
            listOf(Bill("Netflix", "199.00".toBigDecimal(), day(5, 5), HowOften.MONTH)),
            find(spends("Netflix", "199.00", day(2, 5), day(3, 8), day(4, 5)) + spends("Netflix", "50", day(3, 1))),
        )
    }

    @Test
    fun theLastDayOfAShortMonth() = assertEquals(
        listOf("Gym"),
        find(spends("Gym", "300", day(1, 31), day(2, 28), day(3, 31))).map { it.name },
    )

    @Test
    fun notEverythingIsOne() {
        // Only twice, another amount every time, all over the month, and over since January
        assertEquals(emptyList<Bill>(), find(spends("Gym", "300", day(3, 5), day(4, 5))))
        assertEquals(
            emptyList<Bill>(),
            find(spends("Fuel", "300", day(2, 5)) + spends("Fuel", "310", day(3, 5)) + spends("Fuel", "320", day(4, 5))),
        )
        assertEquals(emptyList<Bill>(), find(spends("Haircut", "300", day(2, 1), day(3, 20), day(4, 5))))
        assertEquals(
            emptyList<Bill>(),
            find(spends("Gym", "300", LocalDate.of(2026, 11, 5), LocalDate.of(2026, 12, 5), day(1, 5))),
        )
        // And one that's a bill already
        val gym = spends("Gym", "300", day(2, 5), day(3, 5), day(4, 5))
        assertEquals(1, find(gym).size)
        assertEquals(0, find(gym, listOf(Bill("gym", BigDecimal(300), day(4, 5), HowOften.MONTH))).size)
    }
}
