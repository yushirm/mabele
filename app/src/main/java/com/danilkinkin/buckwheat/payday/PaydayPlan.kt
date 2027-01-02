package com.danilkinkin.buckwheat.payday

import com.danilkinkin.buckwheat.data.DayShares
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** What came in, divided. Everything that isn't for the bills, goals or buffer is for the days. */
data class PaydayPlan(
    val cameIn: BigDecimal,
    val bills: BigDecimal,
    val goals: BigDecimal,
    val buffer: BigDecimal,
) {
    /** Negative when more is set aside than came in. */
    val forDays: BigDecimal get() = cameIn - bills - goals - buffer

    /** For a weekday. Rounded down, so the days never add up to more than there is. */
    fun aDay(from: LocalDate, to: LocalDate, shares: DayShares): BigDecimal =
        forDays.divide(shares.between(from, to).coerceAtLeast(BigDecimal.ONE), 2, RoundingMode.DOWN)
}
