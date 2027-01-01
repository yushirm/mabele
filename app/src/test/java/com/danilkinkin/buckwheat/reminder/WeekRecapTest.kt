package com.danilkinkin.buckwheat.reminder

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

class WeekRecapTest {
    private val monday = LocalDate.of(2027, 1, 11)

    private fun spend(amount: Int, daysAgo: Long, tag: String = "") =
        Transaction(TransactionType.SPENT, BigDecimal(amount), monday.minusDays(daysAgo).toDate(), tag)

    @Test
    fun theLastWholeWeek() {
        val spends = listOf(
            spend(999, 0), spend(50, 1, "Lunch"), spend(40, 5, "fuel"), spend(30, 7, "Fuel"), spend(100, 8), spend(999, 15),
        )
        // 50 + 40 + 30, and 100 the week before
        val expected = WeekRecap(BigDecimal(120), 3, BigDecimal(20), "Fuel")

        assertEquals(expected, weekRecap(spends.sortedBy { it.date }, monday)?.copy(topTag = "Fuel"))
        assertEquals("fuel", weekRecap(spends.sortedBy { it.date }, monday)?.topTag)
        // Still the same week when the phone was off on Monday
        assertEquals(BigDecimal(120), weekRecap(spends, monday.plusDays(2))?.spent)
    }

    @Test
    fun nothingToSay() {
        assertEquals(null, weekRecap(listOf(spend(10, 0), spend(10, 8)), monday))
        assertEquals(null, weekRecap(listOf(spend(10, 2)), monday)?.more)
    }

    @Test
    fun everyMondayAtNine() {
        fun next(day: Int, hour: Int) = nextRecap(LocalDateTime.of(2027, 1, day, hour, 0)).toString()

        assertEquals("2027-01-11T09:00", next(8, 12))
        assertEquals("2027-01-11T09:00", next(11, 8))
        assertEquals("2027-01-18T09:00", next(11, 9))
    }
}
