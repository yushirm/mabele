package com.danilkinkin.buckwheat.quick

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** With fewer, the middle one doesn't say what's usual. */
private const val ENOUGH_TO_BE_USUAL = 3

data class LastTime(
    val cost: BigDecimal,
    val date: LocalDate,
    /** The middle one of everything spent on it. One big shop doesn't move it, like it would an average. */
    val usual: BigDecimal?,
)

/** What a tag cost the last time, before anything came back. Null when it's new. */
fun lastTime(tag: String, spends: List<Transaction>): LastTime? {
    if (tag.isBlank()) return null

    val these = spends
        .filter { it.type == TransactionType.SPENT && it.comment.trim().equals(tag.trim(), ignoreCase = true) }
        .filter { (it.value + it.refunded).signum() > 0 }
    val last = these.maxWithOrNull(compareBy({ it.date }, { it.uid })) ?: return null
    val costs = these.map { it.value + it.refunded }.sorted()
    val middle = costs.size / 2
    val usual = if (costs.size % 2 == 1) costs[middle] else
        (costs[middle - 1] + costs[middle]).divide(BigDecimal(2), 2, RoundingMode.HALF_EVEN)

    return LastTime(
        cost = last.value + last.refunded,
        date = last.date.toLocalDate(),
        usual = usual.takeIf { costs.size >= ENOUGH_TO_BE_USUAL },
    )
}
