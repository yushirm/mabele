package com.danilkinkin.buckwheat.details

import java.math.BigDecimal

data class SlipPart(val amount: BigDecimal, val tag: String)

/**
 * Divides one slip over tags. What isn't given to another tag stays with [firstTag].
 * Null when the others add up to more than the slip.
 */
fun divideSlip(total: BigDecimal, firstTag: String, others: List<SlipPart>): List<SlipPart>? {
    val rest = total - others.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount }

    return when (rest.signum()) {
        -1 -> null
        0 -> others
        else -> listOf(SlipPart(rest, firstTag)) + others
    }
}
