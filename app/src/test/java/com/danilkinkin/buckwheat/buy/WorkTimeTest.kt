package com.danilkinkin.buckwheat.buy

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class WorkTimeTest {
    private fun time(price: String, pay: String) = workTime(BigDecimal(price), BigDecimal(pay))

    @Test
    fun hoursAndMinutes() {
        // 225 / 100 is two and a quarter
        assertEquals(WorkTime(0, 2, 15), time("225", "100"))
        assertEquals(WorkTime(0, 0, 30), time("50", "100"))
        // 1 / 100 of an hour is 0.6 of a minute, and that still takes one
        assertEquals(WorkTime(0, 0, 1), time("1", "100"))
    }

    @Test
    fun longerThanADay() {
        assertEquals(WorkTime(1, 0, 0), time("800", "100"))
        // 19.5 hours is rounded to 20: two days of 8, and 4
        assertEquals(WorkTime(2, 4, 0), time("1950", "100"))
        // 7 hours 59 is still hours
        assertEquals(WorkTime(0, 7, 59), time("798.33", "100"))
    }

    @Test
    fun nonsenseDoesntBreakIt() {
        assert(time("999999999.99", "0.01").days > 0)
    }
}
