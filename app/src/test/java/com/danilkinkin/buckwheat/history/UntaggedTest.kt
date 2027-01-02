package com.danilkinkin.buckwheat.history

import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Date

class UntaggedTest {
    private val rand = ExtendCurrency.getInstance("ZAR")

    private fun spend(value: String, tag: String, time: Long, type: TransactionType = TransactionType.SPENT) =
        Transaction(type, value.toBigDecimal(), Date(time), tag)

    @Test
    fun everySpendWithoutOne() {
        val past = PastBudget(
            BudgetPeriod("800".toBigDecimal(), "EUR", Date(1), Date(20), null),
            listOf(spend("800", "", 1, TransactionType.INCOME), spend("4", " ", 10)),
        )
        val found = untagged(
            listOf(spend("1", "", 30), spend("2", "Lunch", 40), spend("3", "", 50), spend("9", "", 60, TransactionType.MONEY_IN)),
            rand, listOf(past),
        )

        assertEquals(listOf("3 ZAR", "1 ZAR", "4 EUR"), found.map { "${it.transaction.value} ${it.currency.value}" })
    }

    @Test
    fun whatCostTheSameComesFirst() = assertEquals(
        // 25 was coffee before, and lunch is used most
        listOf("Coffee", "lunch", "Fuel"),
        suggestTags(
            spend("25.00", "", 9),
            listOf(
                spend("90", "Lunch", 1), spend("80", "lunch", 2), spend("25", "Coffee", 3), spend("500", "Fuel", 4),
                spend("500", "Fuel", 5), spend("70", "lunch", 6), spend("25", "", 7),
            ),
        ),
    )
}
