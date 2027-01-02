package com.danilkinkin.buckwheat.shop

import java.math.BigDecimal
import java.math.RoundingMode

/** What a pack costs, and how much is in it: grams, millilitres or pieces, as long as both use the same. */
data class Pack(val price: BigDecimal, val size: BigDecimal)

data class Comparison(
    /** 0 or 1. Null when they cost the same. */
    val cheapest: Int?,
    /** What [per] of each costs. */
    val prices: List<BigDecimal>,
    /** 1 for pieces, 100 for grams and millilitres. */
    val per: Int,
    /** How much less the cheapest is, in whole percents. */
    val percentLess: Int,
)

/** Small packs are counted in pieces or kilos, and nobody wants to know what one gram costs. */
private val COUNTED_PER_HUNDRED = BigDecimal(50)

fun compare(first: Pack, second: Pack): Comparison {
    val packs = listOf(first, second)
    val per = if (packs.all { it.size >= COUNTED_PER_HUNDRED }) 100 else 1
    // Multiplied crosswise instead of divided, so a rounding can't pick the winner
    val order = (first.price * second.size).compareTo(second.price * first.size)
    val cheapest = when {
        order < 0 -> 0
        order > 0 -> 1
        else -> null
    }
    val percentLess = if (cheapest == null) BigDecimal.ZERO else {
        val cheap = packs[cheapest]
        val dear = packs[1 - cheapest]

        // 1 - cheap / dear
        BigDecimal(100) - (cheap.price * dear.size * BigDecimal(100))
            .divide(dear.price * cheap.size, 0, RoundingMode.HALF_EVEN)
    }

    return Comparison(
        cheapest = cheapest,
        prices = packs.map { (it.price * per.toBigDecimal()).divide(it.size, 2, RoundingMode.HALF_EVEN) },
        per = per,
        percentLess = percentLess.toInt(),
    )
}
