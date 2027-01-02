package com.danilkinkin.buckwheat.analytics

import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.TagLimits
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class BarsTest {
    private fun day(day: Int) = LocalDate.of(2026, 6, day).toDate()

    private fun spend(amount: Int, tag: String = "") =
        Transaction(TransactionType.SPENT, BigDecimal(amount), day(1), tag)

    private fun budget(first: Int, last: Int, spent: Int, currency: String = "ZAR", ended: Int? = null) = PastBudget(
        BudgetPeriod(BigDecimal(1000), currency, day(first), day(last), ended?.let { day(it) }),
        listOf(spend(spent)),
    )

    @Test
    fun fullestLimitFirst() {
        val limits = TagLimits()
            .with("Lunch", BigDecimal(100))
            .with("groceries", BigDecimal(400))
            .with("Fuel", BigDecimal(50))
        val spends = listOf(spend(60, "Lunch"), spend(50, "lunch"), spend(300, "Groceries"), spend(999, "Other"))

        // 110 of 100, 300 of 400 and nothing of 50
        assertEquals(
            listOf("lunch 110 100.00", "Groceries 300 400.00", "Fuel 0 50.00"),
            usedLimits(limits, spends).map { "${it.tag} ${it.spent} ${it.limit}" },
        )
    }

    @Test
    fun budgetsOfAnyLength() {
        val budgets = spentADay(
            listOf(budget(1, 10, 500), budget(11, 30, 300, ended = 15), budget(16, 17, 90, currency = "EUR"), budget(18, 20, 90))
        )

        // 90 / 3 days, 300 / 5 because it ended early, and 500 / 10
        assertEquals(listOf("30.00", "60.00", "50.00"), budgets.map { it.perDay.toPlainString() })
    }

    @Test
    fun oneIsNothingToCompare() = assertEquals(0, spentADay(listOf(budget(1, 10, 500), budget(11, 20, 0))).size)

    @Test
    fun monthsGoThroughBudgets() {
        fun spend(amount: Int, month: Int, day: Int) =
            Transaction(TransactionType.SPENT, BigDecimal(amount), LocalDate.of(2026, month, day).toDate())

        fun past(vararg spends: Transaction, currency: String = "ZAR") =
            PastBudget(BudgetPeriod(BigDecimal(1000), currency, day(1), day(2), null), spends.toList())

        val rand = ExtendCurrency.getInstance("ZAR")
        val months = spentAMonth(
            current = listOf(spend(40, 7, 1), spend(5, 7, 31)),
            currency = rand,
            pastBudgets = listOf(
                past(spend(100, 6, 30), spend(60, 7, 1)),
                past(spend(7, 7, 2), currency = "EUR"),
                // Bills aren't in it
                past(spend(50, 6, 1), spend(900, 6, 1).copy(type = TransactionType.BILL)),
            ),
        )

        // 40 + 5 + 60, and 100 + 50
        assertEquals(listOf("2026-07 105", "2026-06 150"), months.map { "${it.month} ${it.total}" })
        assertEquals(0, spentAMonth(listOf(spend(40, 7, 1)), rand, emptyList()).size)
    }

    @Test
    fun monthsOfOneTag() {
        fun spend(amount: Int, month: Int, tag: String) =
            Transaction(TransactionType.SPENT, BigDecimal(amount), LocalDate.of(2026, month, 3).toDate(), tag)

        val months = spentAMonth(
            listOf(spend(40, 7, "Lunch"), spend(5, 7, "lunch "), spend(99, 7, "Fuel"), spend(30, 6, "Lunch")),
            ExtendCurrency.getInstance("ZAR"), emptyList(), tag = "Lunch",
        )

        assertEquals(listOf("2026-07 45", "2026-06 30"), months.map { "${it.month} ${it.total}" })
    }
}
