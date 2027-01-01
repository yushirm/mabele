package com.danilkinkin.buckwheat.editor.workOut

import java.math.BigDecimal
import java.math.RoundingMode

const val MOST_PEOPLE = 30

/**
 * Your share of a bill. First into your own currency, then the tip on top, and then split.
 * Rounded once, at the end, so the steps don't add up to a cent more.
 */
fun workOut(amount: BigDecimal, rate: BigDecimal? = null, tipPercent: Int = 0, people: Int = 1): BigDecimal =
    (amount * (rate ?: BigDecimal.ONE) * (100 + tipPercent).toBigDecimal())
        .divide(BigDecimal(100) * people.toBigDecimal(), 2, RoundingMode.HALF_EVEN)
