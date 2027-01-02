package com.danilkinkin.buckwheat.year

import com.danilkinkin.buckwheat.data.ExtendCurrency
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

class YearTest {
    private val rand = ExtendCurrency.getInstance("ZAR")

    private fun row(date: LocalDate, amount: Int, tag: String = "", type: TransactionType = TransactionType.SPENT) =
        Transaction(type, BigDecimal(amount), date.atTime(9, 0).toDate(), tag)

    private fun day(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day)

    private fun past(from: LocalDate, to: LocalDate, vararg rows: Transaction, currency: String = "ZAR") =
        PastBudget(BudgetPeriod(BigDecimal(1000), currency, from.toDate(), to.toDate(), null), rows.toList())

    // A budget over new year, one in euros, and one that's running since 10 January. Today is the 13th.
    private val all = everySpend(
        current = listOf(
            row(day(2027, 1, 10), 50, "Lunch"),
            row(day(2027, 1, 13), 20, "lunch"),
            row(day(2027, 1, 13), 0, "Returned"),
            row(day(2027, 1, 13), 500, "Gift", TransactionType.MONEY_IN),
        ),
        setAside = listOf(
            row(day(2027, 1, 11), 300, "Rent", TransactionType.BILL),
            row(day(2027, 1, 20), 99, "Streaming", TransactionType.BILL),
        ),
        currency = rand,
        start = day(2027, 1, 10),
        finish = day(2027, 1, 30),
        pastBudgets = listOf(
            past(
                day(2026, 12, 30), day(2027, 1, 2),
                row(day(2026, 12, 31), 400, "Party"),
                row(day(2027, 1, 1), 30, "Lunch"),
                row(day(2027, 1, 1), 60, ""),
            ),
            past(day(2027, 1, 3), day(2027, 1, 9), row(day(2027, 1, 4), 999, "Hotel"), currency = "EUR"),
        ),
        today = day(2027, 1, 13),
    )

    @Test
    fun oneYear() {
        val year = yearInMoney(2027, all)!!

        // 50 + 20 + 30 + 60
        assertEquals(160, year.spent.toInt())
        assertEquals(4, year.count)
        // The one on the 20th didn't go off yet
        assertEquals(300, year.bills.toInt())
        // 50 + 20 + 30, and what has no tag isn't one
        assertEquals(listOf("lunch" to 100), year.tags.map { it.first.lowercase() to it.second.toInt() })
        assertEquals(60, year.biggest.value.toInt())
        // 30 + 60
        assertEquals(day(2027, 1, 1) to 90, year.dearestDay.date to year.dearestDay.total.toInt())
        // The 2nd, the 11th and the 12th. The euros had their own days, and today isn't over.
        assertEquals(3, year.daysWithoutSpending)
        assertEquals(listOf("2027-01 160"), year.months.map { "${it.month} ${it.total}" })
    }

    @Test
    fun theYearBefore() {
        assertEquals(listOf(2027, 2026), all.years)
        val year = yearInMoney(2026, all)!!

        assertEquals(400, year.spent.toInt())
        // The 30th
        assertEquals(1, year.daysWithoutSpending)
        assertEquals(0, year.bills.signum())
        assertNull(yearInMoney(2025, all))
    }
}
