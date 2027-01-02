package com.danilkinkin.buckwheat.analytics

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class LastsTest {
    private fun day(day: Int) = LocalDate.of(2027, 1, 1).plusDays(day - 1L)

    private fun spends(tag: String, vararg days: Pair<Int, Int>) =
        days.map { (day, amount) -> Transaction(TransactionType.SPENT, BigDecimal(amount), day(day).atTime(9, 0).toDate(), tag) }

    @Test
    fun whatWasBoughtLastIsntUsedUpYet() = assertEquals(
        // 200 + 300 over the 20 days from the 1st to the 21st, and 10 days each
        listOf(Lasts("Electricity", 10, BigDecimal("25.00"), day(31))),
        lasts(spends("electricity", 1 to 200, 9 to 300) + spends("Electricity", 21 to 900), today = day(22)),
    )

    @Test
    fun twoOnOneDayAreOneTime() = assertEquals(
        // 60 + 40 + 100 over 10 days
        listOf(Lasts("Petrol", 5, BigDecimal("20.00"), day(16))),
        lasts(spends("Petrol", 1 to 60, 1 to 40, 6 to 100, 11 to 70), today = day(11)),
    )

    @Test
    fun theFirstToRunOutIsOnTop() = assertEquals(
        listOf("Petrol", "Dog food"),
        lasts(
            spends("Dog food", 1 to 100, 11 to 100, 21 to 100) + spends("Petrol", 1 to 100, 8 to 100, 15 to 100),
            today = day(21),
        ).map { it.tag },
    )

    @Test
    fun leavesOutWhatSaysNothing() {
        // Twice, every day, and something that stopped long ago
        assertEquals(emptyList<Lasts>(), lasts(spends("Petrol", 1 to 100, 8 to 100), day(9)))
        assertEquals(emptyList<Lasts>(), lasts(spends("Lunch", 1 to 50, 2 to 50, 3 to 50, 5 to 50), day(5)))
        assertEquals(emptyList<Lasts>(), lasts(spends("Petrol", 1 to 100, 6 to 100, 11 to 100), day(90)))
    }
}
