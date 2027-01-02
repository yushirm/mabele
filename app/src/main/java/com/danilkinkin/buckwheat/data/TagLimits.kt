package com.danilkinkin.buckwheat.data

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toLocalDate
import org.json.JSONObject
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** How much each tag may cost in one budget. Lunch and lunch are the same tag. */
data class TagLimits(private val limits: Map<String, BigDecimal> = emptyMap()) {
    /** By tag in small letters. */
    val all: Map<String, BigDecimal> get() = limits

    operator fun get(tag: String): BigDecimal? = limits[keyOf(tag)]

    /** Null takes the limit off. */
    fun with(tag: String, limit: BigDecimal?) = TagLimits(
        if (limit == null) limits - keyOf(tag) else limits + (keyOf(tag) to limit.setScale(2))
    )

    /** The limit goes along. When two tags become one, the one that stays keeps its own. */
    fun renamed(from: String, to: String): TagLimits {
        val limit = this[to] ?: this[from]

        return with(from, null).with(to, limit)
    }

    /** Null when there's nothing to keep. */
    fun write(): String? = if (limits.isEmpty()) null else JSONObject().apply {
        limits.toSortedMap().forEach { (tag, limit) -> put(tag, limit.toPlainString()) }
    }.toString()

    companion object {
        private fun keyOf(tag: String) = tag.trim().lowercase()

        fun read(text: String?): TagLimits {
            val json = JSONObject(text ?: return TagLimits())

            return TagLimits(json.keys().asSequence().associateWith { tag ->
                json.getString(tag).toBigDecimal().also { require(it.signum() > 0) }
            })
        }
    }
}

/** What a tag cost in this budget, next to its limit. */
data class NearLimit(val spent: BigDecimal, val limit: BigDecimal, val isForWeek: Boolean = false) {
    /** Negative when it's over. */
    val left: BigDecimal get() = limit - spent

    /** Whether the last [amount] took it past 80% or past the limit, so it's said once and not at every spend. */
    fun isPassedBy(amount: BigDecimal): Boolean {
        val before = spent - amount

        return listOf(BigDecimal("0.8"), BigDecimal.ONE).any {
            // 80% is nearly there. All of it is still fine, more isn't.
            if (it < BigDecimal.ONE) before < limit * it && spent >= limit * it else before <= limit && spent > limit
        }
    }
}

/** Weeks start on Monday, like the recap. */
fun isInWeekOf(day: LocalDate, spend: Transaction): Boolean {
    val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    return spend.date.toLocalDate() in monday..monday.plusDays(6)
}

/** What went to [tag], out of these spends. */
fun List<Transaction>.spentOn(tag: String): BigDecimal = this
    .filter { it.type == TransactionType.SPENT && it.comment.trim().equals(tag.trim(), ignoreCase = true) }
    .fold(BigDecimal.ZERO) { sum, it -> sum + it.value }
