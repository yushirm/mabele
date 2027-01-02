package com.danilkinkin.buckwheat.quick

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class LastTimeTest {
    private fun day(day: Int) = LocalDate.of(2027, 1, day)

    private fun spend(day: Int, amount: Int, tag: String = "Lunch", refunded: Int = 0) = Transaction(
        TransactionType.SPENT, BigDecimal(amount), day(day).toDate(), tag, refunded = BigDecimal(refunded),
    )

    @Test
    fun theLastOneAndTheMiddleOne() {
        val spends = listOf(spend(5, 60), spend(1, 40), spend(3, 900), spend(2, 50, "lunch "), spend(9, 7, "Fuel"))
        val last = lastTime("Lunch", spends)!!

        assertEquals(day(5), last.date)
        assertEquals(BigDecimal(60), last.cost)
        // 40, 50, 60 and 900: between 50 and 60, whatever the 900 was
        assertEquals(BigDecimal("55.00"), last.usual)
    }

    @Test
    fun twoArentUsual() = assertNull(lastTime("Lunch", listOf(spend(1, 40), spend(2, 50)))!!.usual)

    @Test
    fun whatItCostBeforeARefund() =
        assertEquals(BigDecimal(100), lastTime("Lunch", listOf(spend(1, 30, refunded = 70)))!!.cost)

    @Test
    fun nothingToSay() {
        assertNull(lastTime("Lunch", listOf(spend(1, 40, "Fuel"))))
        assertNull(lastTime("", listOf(spend(1, 40, ""))))
        assertNull(lastTime("Lunch", listOf(spend(1, 40).copy(type = TransactionType.MONEY_IN))))
    }
}
