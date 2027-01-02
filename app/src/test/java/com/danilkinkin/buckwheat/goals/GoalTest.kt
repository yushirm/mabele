package com.danilkinkin.buckwheat.goals

import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.math.BigDecimal
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class GoalTest {
    private val rand = ExtendCurrency.getInstance("ZAR")

    private fun day(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun aside(amount: Int, name: String, date: LocalDate, type: TransactionType = TransactionType.BILL) =
        Transaction(type, BigDecimal(amount), date.toDate(), name)

    private fun past(currency: String, vararg rows: Transaction) =
        PastBudget(BudgetPeriod(BigDecimal(1000), currency, day(1, 1).toDate(), day(1, 31).toDate(), null), rows.toList())

    private fun progress(goal: Goal, rows: List<Transaction> = emptyList(), past: List<PastBudget> = emptyList()) =
        progressOf(goal, rows, rand, past, today = day(2, 10))

    @Test
    fun addsUpEveryBudget() {
        val result = progress(
            Goal("Laptop", BigDecimal(1000), already = BigDecimal(100)),
            rows = listOf(
                aside(200, "laptop", day(2, 10)),
                aside(50, "Rent", day(2, 1)),
                // A bill that goes off later isn't saved yet
                aside(200, "Laptop", day(2, 11)),
                // Something bought under that tag isn't either
                aside(30, "Laptop", day(2, 2), TransactionType.SPENT),
            ),
            past = listOf(
                past("ZAR", aside(200, "Laptop", day(1, 10))),
                past("EUR", aside(75, "Laptop", day(1, 10))),
            ),
        )

        // 100 + 200 + 200
        assertEquals(0, result.saved.compareTo(BigDecimal(500)))
        assertEquals(0, result.left.compareTo(BigDecimal(500)))
        assertEquals(0.5f, result.share)
        assertFalse(result.isReached)
    }

    @Test
    fun saysWhatToPutInEachMonth() {
        fun perMonth(by: LocalDate?) = progress(Goal("Laptop", BigDecimal(1000), by = by)).perMonth?.toInt()

        // The 10th of March, April, May and June
        assertEquals(250, perMonth(day(6, 10)))
        // A day more is a fifth time
        assertEquals(200, perMonth(day(6, 11)))
        // 1000 / 3 is 333.33, and 3 times 333 isn't enough
        assertEquals(334, perMonth(day(5, 10)))
        assertEquals(1000, perMonth(day(2, 20)))
        assertNull(perMonth(null))
        assertNull(perMonth(day(2, 10)))
    }

    @Test
    fun aReachedGoal() {
        val result = progress(
            Goal("Laptop", BigDecimal(300), by = day(6, 1)),
            rows = listOf(aside(400, "Laptop", day(2, 1))),
        )

        assertTrue(result.isReached)
        assertEquals(1f, result.share)
        assertEquals(0, result.left.signum())
        assertNull(result.perMonth)
    }

    @Test
    fun isStoredAsText() {
        val goals = listOf(
            Goal("Laptop", BigDecimal("9000.50"), BigDecimal(100), day(6, 1)),
            Goal("Mom's trip", BigDecimal(500)),
        )

        assertEquals(goals, readGoals(writeGoals(goals)))
        assertNull(writeGoals(emptyList()))
        assertThrows(Exception::class.java) { readGoals(writeGoals(listOf(Goal("No", BigDecimal.ZERO)))) }
    }
}
