package com.danilkinkin.buckwheat.history

import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.BudgetPeriod
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Date

class FindSpendsTest {
    private val rand = ExtendCurrency.getInstance("ZAR")

    private fun spend(value: String, tag: String, time: Long, type: TransactionType = TransactionType.SPENT) =
        Transaction(type, value.toBigDecimal(), Date(time), tag)

    private val current = listOf(
        spend("49.99", "Coffee beans", 30),
        spend("500", "Sold a coffee table", 40, TransactionType.MONEY_IN),
        spend("120", "Fuel", 50),
        spend("120", "", 55, TransactionType.SET_DAILY_BUDGET).copy(type = TransactionType.SPENT),
    )
    private val past = PastBudget(
        period = BudgetPeriod("800".toBigDecimal(), "EUR", Date(1), Date(20), null),
        transactions = listOf(
            spend("800", "", 1, TransactionType.INCOME),
            spend("4", "coffee", 10),
        ),
    )

    private fun find(query: String) =
        findSpends(query, current, rand, listOf(past)).map { it.transaction.comment }

    @Test
    fun findsTagsInEveryBudgetNewestFirst() =
        assertEquals(listOf("Sold a coffee table", "Coffee beans", "coffee"), find(" COFFEE "))

    @Test
    fun findsAmounts() {
        assertEquals(listOf("Coffee beans"), find("49"))
        assertEquals(listOf("Coffee beans"), find("49,99"))
        assertEquals(listOf("", "Fuel"), find("120"))
        // The budget itself isn't a spend
        assertEquals(emptyList<String>(), find("800"))
    }

    @Test
    fun keepsTheCurrencyOfThePastBudget() = assertEquals(
        listOf("ZAR", "ZAR", "EUR"),
        findSpends("coffee", current, rand, listOf(past)).map { it.currency.value },
    )

    @Test
    fun nothingTypedFindsNothing() = assertEquals(emptyList<String>(), find("  "))

    @Test
    fun addsUpEachTag() {
        val totals = tagTotals(
            current = listOf(
                spend("40", "Lunch", 30),
                spend("60", "lunch ", 40),
                spend("900", "Lunch money", 41, TransactionType.MONEY_IN),
                spend("20", "", 42),
                spend("300", "Fuel", 43),
            ),
            currentCurrency = rand,
            pastBudgets = listOf(
                past.copy(
                    period = past.period.copy(currency = "ZAR"),
                    transactions = listOf(spend("5", "Lunch", 10)),
                ),
                past,
            ),
        )

        // 40 + 60 + 5, and other currencies stay apart
        assertEquals(
            listOf("fuel 1 300 ZAR", "lunch 3 105 ZAR", "coffee 1 4 EUR"),
            totals.map { "${it.tag.lowercase()} ${it.count} ${it.total} ${it.currency.value}" },
        )
    }

    @Test
    fun asTextForSomeoneElse() {
        fun found(amount: String, tag: String, type: TransactionType = TransactionType.SPENT) =
            Found(Transaction(type, amount.toBigDecimal(), java.time.LocalDate.of(2027, 1, 5).toDate(), tag), rand)

        assertEquals(
            "Lunch, 2 spends\n\n5 Jan 2027, R45, Lunch\n5 Jan 2027, R20\n5 Jan 2027, + R500, Gift",
            foundAsText(
                listOf(found("45", "Lunch"), found("20", ""), found("500", "Gift", TransactionType.MONEY_IN)),
                "Lunch, 2 spends",
            ) { "R${it.transaction.value}" },
        )
    }

    @Test
    fun looksInNotesToo() {
        val spend = spend("70", "Groceries", 60).copy(note = "From the market")

        assertEquals(1, findSpends("market", listOf(spend), rand, emptyList()).size)
    }
}
