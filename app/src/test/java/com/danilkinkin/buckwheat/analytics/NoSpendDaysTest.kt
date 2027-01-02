package com.danilkinkin.buckwheat.analytics

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class NoSpendDaysTest {
    private fun day(day: Int) = LocalDate.of(2027, 1, day)

    private fun on(vararg days: Int, target: Int = 4, today: Int) = noSpendDays(
        target = target,
        spends = days.map { Transaction(TransactionType.SPENT, BigDecimal(10), day(it).atTime(9, 0).toDate()) },
        start = day(1),
        lastDay = day(10),
        today = day(today),
    )

    @Test
    fun countsTheDaysThatAreOver() {
        // The 2nd, 4th and 5th. The 6th to the 10th can still be one.
        assertEquals(NoSpendDays(target = 4, done = 3, daysLeft = 5), on(1, 1, 3, today = 6))
        // Something was bought today
        assertEquals(NoSpendDays(target = 4, done = 3, daysLeft = 4), on(1, 3, 6, today = 6))
    }

    @Test
    fun theFirstAndTheLastDay() {
        assertEquals(NoSpendDays(target = 4, done = 0, daysLeft = 10), on(today = 1))
        assertEquals(NoSpendDays(target = 4, done = 9, daysLeft = 1), on(today = 10))
        // The budget is over
        assertEquals(NoSpendDays(target = 4, done = 9, daysLeft = 0), on(5, today = 11))
    }

    @Test
    fun saysWhenItDoesntFitAnyMore() {
        // Two done on the 8th, and three left at most
        assertEquals(true, on(1, 2, 3, 4, 5, target = 5, today = 8).canStillMakeIt)
        assertEquals(false, on(1, 2, 3, 4, 5, target = 6, today = 8).canStillMakeIt)
        assertEquals(true, on(1, target = 4, today = 6).isReached)
    }
}
