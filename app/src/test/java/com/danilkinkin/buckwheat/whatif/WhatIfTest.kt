package com.danilkinkin.buckwheat.whatif

import com.danilkinkin.buckwheat.buy.MoneyNow
import com.danilkinkin.buckwheat.data.DayShares
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class WhatIfTest {
    // A Monday, with the whole week to go
    private val monday = LocalDate.of(2026, 6, 1)

    private fun now(left: Int, shares: DayShares = DayShares(), days: Long = 6) =
        MoneyNow(BigDecimal(left), BigDecimal.ZERO, monday, monday.plusDays(days), shares)

    private fun whatIf(left: Int, perDay: Int, shares: DayShares = DayShares()) =
        whatIf(now(left, shares), BigDecimal(perDay))

    @Test
    fun lasts() {
        // 600 - 6 * 80
        assertEquals(WhatIf(BigDecimal(120), null), whatIf(600, 80))
        // Exactly enough is enough
        assertEquals(WhatIf(BigDecimal.ZERO, null), whatIf(600, 100))
        assertEquals(WhatIf(BigDecimal(600), null), whatIf(600, 0))
    }

    @Test
    fun runsOut() {
        // 600 - 4 * 130 = 80 after Friday, and Saturday costs 130
        assertEquals(WhatIf(BigDecimal(-180), monday.plusDays(5)), whatIf(600, 130))
    }

    @Test
    fun weekendsCostMore() {
        // Four weekdays of 60, and two days of 120
        assertEquals(WhatIf(BigDecimal(120), null), whatIf(600, 60, DayShares(BigDecimal(2))))
    }

    @Test
    fun onTheLastDayNothingChanges() {
        assertEquals(WhatIf(BigDecimal(50), null), whatIf(now(50, days = 0), BigDecimal(100)))
    }
}
