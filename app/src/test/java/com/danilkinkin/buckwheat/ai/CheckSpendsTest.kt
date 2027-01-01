package com.danilkinkin.buckwheat.ai

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CheckSpendsTest {
    private fun day(day: Int) = LocalDate.of(2027, 1, day)

    private fun listed(day: Int, amount: Int, tag: String = "", isMoneyIn: Boolean = false) =
        ListedSpend(day(day), amount.toBigDecimal().setScale(2), tag, isMoneyIn)

    private fun logged(
        day: Int,
        amount: Int,
        tag: String = "",
        refunded: Int = 0,
        type: TransactionType = TransactionType.SPENT,
    ) = Transaction(type, amount.toBigDecimal(), day(day).atTime(20, 15).toDate(), tag, refunded = refunded.toBigDecimal())

    private fun checks(spends: List<ListedSpend>, history: List<Transaction>) = checkSpends(spends, history).map { it.check }

    @Test
    fun twoInTheListAndOneLogged() {
        val checked = checkSpends(listOf(listed(5, 25), listed(5, 25)), listOf(logged(5, 25)))

        assertEquals(listOf(Check.THERE, Check.NEW), checked.map { it.check })
        assertEquals(listOf(false, true), checked.map { it.isPicked })
    }

    @Test
    fun theSameListAgain() {
        val list = listOf(listed(4, 25, "Coffee"), listed(4, 25, "Coffee"), listed(5, 25, "Coffee"))
        val history = listOf(logged(4, 25, "Coffee"), logged(4, 25, "Coffee"), logged(5, 25, "Coffee"))

        assertEquals(List(3) { Check.THERE }, checks(list, history))
    }

    @Test
    fun banksAreLate() {
        val history = listOf(logged(5, 25, "Lunch"))

        assertEquals(listOf(Check.MAYBE_THERE), checks(listOf(listed(10, 25, "SHOP")), history))
        assertEquals(listOf(Check.NEW), checks(listOf(listed(11, 25, "SHOP")), history))
        // Nothing is on a statement before it's paid
        assertEquals(listOf(Check.NEW), checks(listOf(listed(4, 25, "SHOP")), history))
    }

    @Test
    fun aGuessNeverTakesASureOne() {
        // The 25 of the 6th was logged. The one before it is new, whatever comes first.
        val checked = checkSpends(listOf(listed(7, 25), listed(6, 25)), listOf(logged(6, 25)))

        assertEquals(listOf(day(6), day(7)), checked.map { it.spend.date })
        assertEquals(listOf(Check.THERE, Check.NEW), checked.map { it.check })
    }

    @Test
    fun refundsCountForWhatItCost() {
        // 100, and 40 came back
        val history = listOf(logged(5, 60, refunded = 40))

        assertEquals(listOf(Check.THERE), checks(listOf(listed(5, 100)), history))
        assertEquals(listOf(Check.THERE), checks(listOf(listed(5, 60)), history))
        assertEquals(listOf(Check.NEW), checks(listOf(listed(5, 40)), history))
    }

    @Test
    fun moneyInIsNotASpend() {
        val checked = checkSpends(listOf(listed(5, 25, isMoneyIn = true)), listOf(logged(5, 25)))

        assertEquals(Check.NEW, checked.single().check)
        // A salary may be in the budget already
        assertEquals(false, checked.single().isPicked)
        assertEquals(
            listOf(Check.THERE),
            checks(listOf(listed(5, 25, isMoneyIn = true)), listOf(logged(5, 25, type = TransactionType.MONEY_IN))),
        )
    }

    @Test
    fun onlyThisBudgetUpToToday() {
        val list = listOf(listed(1, 1), listed(2, 1), listed(5, 1), listed(6, 1))

        assertEquals(listOf(2, 5), list.within(day(2), day(5)).map { it.date.dayOfMonth })
    }
}
