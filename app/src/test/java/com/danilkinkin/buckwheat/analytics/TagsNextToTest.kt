package com.danilkinkin.buckwheat.analytics

import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class TagsNextToTest {
    private fun spend(amount: Int, tag: String, hour: Int = 9, minute: Int = 30) = Transaction(
        TransactionType.SPENT, BigDecimal(amount), LocalDate.of(2027, 1, 5).atTime(hour, minute).toDate(), tag,
    )

    @Test
    fun theBiggestChangeFirst() {
        val tags = tagsNextTo(
            now = listOf(spend(100, "Lunch"), spend(50, "lunch"), spend(500, "Groceries"), spend(30, "")),
            before = listOf(spend(120, "Lunch"), spend(480, "groceries"), spend(300, "Fuel")),
        )

        // Less 300, more 30 and more 20
        assertEquals(
            listOf("Fuel 0 300", "lunch 150 120", "Groceries 500 480"),
            tags.map { "${it.tag} ${it.now} ${it.before}" },
        )
    }

    @Test
    fun nothingToCompareWith() {
        assertEquals(0, tagsNextTo(listOf(spend(100, "Lunch")), emptyList()).size)
        assertEquals(0, tagsNextTo(listOf(spend(100, "Lunch")), listOf(spend(10, ""))).size)
    }

    @Test
    fun findsTheBudgetBefore() {
        fun budget(uid: Int, month: Int, currency: String = "ZAR") = PastBudget(
            BudgetPeriod(
                BigDecimal(1000), currency, LocalDate.of(2026, month, 1).toDate(), LocalDate.of(2026, month, 28).toDate(),
                null, uid = uid,
            ),
            emptyList(),
        )
        val budgets = listOf(budget(1, 5), budget(2, 6), budget(3, 7, "EUR"), budget(4, 8))

        assertEquals(1, budgets.before(budgets[1])?.period?.uid)
        assertNull(budgets.before(budgets[0]))
        // The one right before has another currency
        assertNull(budgets.before(budgets[3]))
    }

    @Test
    fun partsOfTheDay() {
        assertEquals(
            listOf(PartOfDay.NIGHT, PartOfDay.MORNING, PartOfDay.AFTERNOON, PartOfDay.EVENING, PartOfDay.NIGHT),
            listOf(4, 5, 12, 21, 22).map { PartOfDay.at(it) },
        )

        val nine = (1..9).map { spend(10, "", hour = 8) }
        // From a list, so without a real time
        assertEquals(0, partsOfDay(nine + spend(500, "", hour = 12, minute = 0)).size)

        // 90 and 30 of 120
        val parts = partsOfDay(nine + spend(30, "", hour = 23))
        assertEquals(75, parts[PartOfDay.MORNING])
        assertEquals(25, parts[PartOfDay.NIGHT])
        assertEquals(0, parts[PartOfDay.EVENING])
    }
}
