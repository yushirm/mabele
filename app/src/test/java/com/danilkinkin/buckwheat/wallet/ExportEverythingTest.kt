package com.danilkinkin.buckwheat.wallet

import com.danilkinkin.buckwheat.ai.ListedSpend
import com.danilkinkin.buckwheat.ai.readSpendList
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ExportEverythingTest {
    private fun day(day: Int) = LocalDate.of(2027, 1, day)

    private fun entry(amount: String, day: Int, tag: String, type: TransactionType = TransactionType.SPENT) =
        Transaction(type, amount.toBigDecimal(), day(day).atTime(14, 30).toDate(), tag)

    private val text = StringBuilder().also {
        writeEverythingCSV(
            it,
            listOf(
                BudgetToExport(
                    day(11), "ZAR",
                    listOf(entry("500", 12, "Gift", TransactionType.MONEY_IN), entry("45.50", 11, "Bread, milk")),
                ),
                BudgetToExport(day(1), null, listOf(entry("20", 2, "").copy(refunded = "10".toBigDecimal()))),
            ),
        )
    }.toString()

    @Test
    fun oldestFirst() = assertEquals(
        listOf(
            "budget_start,date,amount,tag,type,refunded,currency,note",
            "2027-01-01,2027-01-02 14:30,20,,spend,10,,",
            "2027-01-11,2027-01-11 14:30,45.50,\"Bread, milk\",spend,0,ZAR,",
            "2027-01-11,2027-01-12 14:30,500,Gift,money in,0,ZAR,",
        ),
        text.lines().filter { it.isNotEmpty() },
    )

    @Test
    fun canBeReadBack() = assertEquals(
        listOf(
            ListedSpend(day(2), "20.00".toBigDecimal()),
            ListedSpend(day(11), "45.50".toBigDecimal(), "Bread, milk"),
            ListedSpend(day(12), "500.00".toBigDecimal(), "Gift", isMoneyIn = true),
        ),
        readSpendList(text)!!.spends,
    )
}
