package com.danilkinkin.buckwheat.payoff

import java.math.BigDecimal
import java.math.RoundingMode

/** A hundred years. Nobody pays that long, so it's never. */
private const val MOST_MONTHS = 1200

/** How long it takes, and what it costs on top. */
data class PayOff(val months: Int, val interest: BigDecimal)

/**
 * Pays [perMonth] until nothing is left, with a twelfth of the [yearlyRate] added every month before paying.
 * Null when that never happens, because the interest is as much as what's paid.
 */
fun payOff(debt: BigDecimal, yearlyRate: BigDecimal, perMonth: BigDecimal): PayOff? {
    var left = debt
    var interest = BigDecimal.ZERO.setScale(2)

    for (month in 1..MOST_MONTHS) {
        val added = (left * yearlyRate).divide(BigDecimal(1200), 2, RoundingMode.HALF_EVEN)

        if (perMonth <= added) return null

        interest += added
        left = left + added - perMonth
        if (left.signum() <= 0) return PayOff(month, interest)
    }

    return null
}
