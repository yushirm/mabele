package com.danilkinkin.buckwheat.whatif

import com.danilkinkin.buckwheat.buy.MoneyNow
import java.math.BigDecimal
import java.time.LocalDate

/** Where the budget ends. */
data class WhatIf(
    /** Negative when it doesn't last. */
    val leftAtTheEnd: BigDecimal,
    /** The first day there isn't enough. Null when it lasts. */
    val runsOut: LocalDate?,
)

/** If every day after today cost [perDay], and a weekend day as much more as it gets more. */
fun whatIf(now: MoneyNow, perDay: BigDecimal): WhatIf {
    var left = now.left
    var runsOut: LocalDate? = null

    generateSequence(now.today.plusDays(1)) { it.plusDays(1) }.takeWhile { it <= now.finish }.forEach {
        left -= perDay * now.shares.of(it)
        if (left.signum() < 0 && runsOut == null) runsOut = it
    }

    return WhatIf(left, runsOut)
}
