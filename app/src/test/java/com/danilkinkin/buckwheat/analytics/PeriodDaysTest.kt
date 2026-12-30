package com.danilkinkin.buckwheat.analytics

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PeriodDaysTest {
    private fun day(day: Int) = LocalDate.of(2026, 3, day)

    private fun entry(type: TransactionType, value: Int, day: Int) =
        Transaction(type, value.toBigDecimal(), day(day).toDate())

    @Test
    fun showsEveryDay() {
        val days = periodDays(
            transactions = listOf(
                entry(TransactionType.SET_DAILY_BUDGET, 100, 1),
                entry(TransactionType.SPENT, 80, 1),
                entry(TransactionType.SPENT, 50, 1),
                // Nothing on the 2nd: the app wasn't opened
                entry(TransactionType.SET_DAILY_BUDGET, 90, 3),
                entry(TransactionType.MONEY_IN, 500, 3),
                entry(TransactionType.SPENT, 20, 3),
            ),
            start = day(1),
            finish = day(5),
            today = day(3),
            comingAllowance = 95.toBigDecimal(),
        )

        assertEquals(
            listOf("1: 130 of 100", "2: 0 of 100", "3: 20 of 90", "4: null of 95", "5: null of 95"),
            days.map { "${it.date.dayOfMonth}: ${it.spent} of ${it.allowance}" },
        )
        assertEquals(listOf(true, false, false, false, false), days.map { it.isOver })
    }
}
