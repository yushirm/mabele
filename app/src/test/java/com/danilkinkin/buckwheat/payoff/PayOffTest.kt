package com.danilkinkin.buckwheat.payoff

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class PayOffTest {
    private fun plan(debt: Int, rate: Int, perMonth: Int) =
        payOff(BigDecimal(debt), BigDecimal(rate), BigDecimal(perMonth))

    @Test
    fun withoutInterestItsOnlyDividing() {
        assertEquals(PayOff(10, BigDecimal("0.00")), plan(1000, 0, 100))
        // The last one is smaller
        assertEquals(PayOff(4, BigDecimal("0.00")), plan(1000, 0, 300))
        assertEquals(PayOff(1, BigDecimal("0.00")), plan(1000, 0, 5000))
    }

    @Test
    fun addsATwelfthEveryMonth() {
        // 12% a year is 1% a month. 1000 + 10 - 500 = 510, + 5.10 - 500 = 15.10, + 0.15 and it's gone
        assertEquals(PayOff(3, BigDecimal("15.25")), plan(1000, 12, 500))
    }

    @Test
    fun payingMoreSavesInterest() {
        val slow = plan(10000, 24, 300)!!
        val fast = plan(10000, 24, 500)!!

        assertEquals(true, fast.months < slow.months)
        assertEquals(true, fast.interest < slow.interest)
    }

    @Test
    fun someNeverEnd() {
        // 1% of 1000 is exactly what's paid
        assertNull(plan(1000, 12, 10))
        assertNull(plan(1000, 12, 5))
        // And a hundred years is never too
        assertNull(plan(1_000_000, 0, 1))
    }
}
