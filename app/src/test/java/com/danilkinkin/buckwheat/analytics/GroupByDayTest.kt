package com.danilkinkin.buckwheat.analytics

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

class GroupByDayTest {
    private fun row(type: TransactionType, amount: Int, day: Int, hour: Int) = Transaction(
        type, BigDecimal(amount), LocalDateTime.of(2026, 3, day, hour, 0).toDate(),
    )

    @Test
    fun onlySpendsCountAsSpending() {
        // Budget set at 10:00, then a coffee from 08:00 is added
        val day = groupByDay(
            listOf(
                row(TransactionType.SPENT, 30, day = 1, hour = 8),
                row(TransactionType.INCOME, 1000, day = 1, hour = 10),
                row(TransactionType.SET_DAILY_BUDGET, 100, day = 1, hour = 10),
                row(TransactionType.SPENT, 20, day = 1, hour = 12),
                row(TransactionType.TOP_UP, 500, day = 1, hour = 13),
            )
        ).getValue(LocalDate.of(2026, 3, 1))

        // 30 + 20, without the daily budget or the top-up
        assertEquals(BigDecimal(50), day.spending)
        assertEquals(BigDecimal(100), day.budget)
        assertEquals(2, day.spends.size)
    }

    @Test
    fun dayTheAppWasNotOpenedUsesTheLastDailyBudget() {
        val days = groupByDay(
            listOf(
                row(TransactionType.SET_DAILY_BUDGET, 100, day = 1, hour = 10),
                row(TransactionType.SPENT, 40, day = 2, hour = 9),
                row(TransactionType.SET_DAILY_BUDGET, 90, day = 3, hour = 9),
            )
        )

        assertEquals(BigDecimal(100), days.getValue(LocalDate.of(2026, 3, 2)).budget)
        assertEquals(BigDecimal(40), days.getValue(LocalDate.of(2026, 3, 2)).spending)
        assertEquals(BigDecimal(90), days.getValue(LocalDate.of(2026, 3, 3)).budget)
        assertEquals(BigDecimal.ZERO, days.getValue(LocalDate.of(2026, 3, 3)).spending)
    }

    @Test
    fun aSpreadSpendDoesntMakeADayGoOver() {
        val day = java.time.LocalDate.of(2027, 1, 5).atTime(9, 0).toDate()
        val days = groupByDay(
            listOf(
                Transaction(TransactionType.SET_DAILY_BUDGET, BigDecimal(100), day),
                Transaction(TransactionType.SPENT, BigDecimal(40), day),
                Transaction(TransactionType.SPENT, BigDecimal(900), day, "Car", isSpread = true),
            )
        ).values.single()

        assertEquals(0, days.spending.compareTo(BigDecimal(40)))
        assertEquals(2, days.spends.size)
    }
}
