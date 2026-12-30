package com.danilkinkin.buckwheat.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class PaceTest {
    // 1000 for 10 days
    private fun pace(before: Int, today: Int, day: Int) = paceOf(
        budget = 1000.toBigDecimal(),
        spentBeforeToday = before.toBigDecimal(),
        spentToday = today.toBigDecimal(),
        start = LocalDate.of(2026, 3, 1),
        finish = LocalDate.of(2026, 3, 10),
        today = LocalDate.of(2026, 3, day),
    )

    @Test
    fun saysWhatWillBeLeft() {
        // 320 / 4 finished days = 80 a day. 80 * 10 = 800.
        val pace = pace(before = 320, today = 0, day = 5)!!

        assertEquals("80.00".toBigDecimal(), pace.perDay)
        assertEquals("200.00".toBigDecimal(), pace.leftAtTheEnd)
        assertNull(pace.runsOut)
        // Something small today doesn't change it
        assertEquals(pace, pace(before = 320, today = 50, day = 5))
    }

    @Test
    fun aBigDayCounts() {
        // 1000 - 320 - 230 today - 80 * 5 days
        val pace = pace(before = 320, today = 230, day = 5)!!

        assertEquals("50.00".toBigDecimal(), pace.leftAtTheEnd)
    }

    @Test
    fun saysWhenItRunsOut() {
        // 600 / 4 = 150 a day. After today 1000 - 750 = 250, enough for the 6th and not the 7th.
        val pace = pace(before = 600, today = 0, day = 5)!!

        assertEquals("-500.00".toBigDecimal(), pace.leftAtTheEnd)
        assertEquals(LocalDate.of(2026, 3, 7), pace.runsOut)

        // 1000 - 900 leaves 100, and a day costs 225
        assertEquals(LocalDate.of(2026, 3, 5), pace(before = 900, today = 0, day = 5)!!.runsOut)
    }

    @Test
    fun exactlyEnoughLasts() {
        // 300 / 3 = 100 a day, 1000 in all
        assertNull(pace(before = 300, today = 0, day = 4)!!.runsOut)
        assertEquals("0.00".toBigDecimal(), pace(before = 300, today = 0, day = 4)!!.leftAtTheEnd)
    }

    @Test
    fun staysQuietWhenItCannotTell() {
        // Two finished days say too little
        assertNull(pace(before = 200, today = 100, day = 3))
        assertNull(pace(before = 0, today = 50, day = 5))
        // Already gone, and already the last day
        assertNull(pace(before = 900, today = 100, day = 5))
        assertNull(pace(before = 500, today = 0, day = 10))
    }
}
