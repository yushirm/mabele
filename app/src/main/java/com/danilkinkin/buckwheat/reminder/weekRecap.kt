package com.danilkinkin.buckwheat.reminder

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

internal val MORNING = LocalTime.of(9, 0)

data class WeekRecap(
    val spent: BigDecimal,
    val count: Int,
    /** Compared with the week before. Negative when it's less. Null without spends that week. */
    val more: BigDecimal?,
    /** Where most of it went. */
    val topTag: String?,
)

/** Monday morning, when the whole week is over. */
fun nextRecap(now: LocalDateTime): LocalDateTime {
    val monday = now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY)).atTime(MORNING)

    return if (monday > now) monday else monday.plusWeeks(1)
}

/** The last whole week before [today], Monday to Sunday. Null when nothing was spent. */
fun weekRecap(spends: List<Transaction>, today: LocalDate): WeekRecap? {
    val end = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    fun week(start: LocalDate) = spends.filter {
        it.date.toLocalDate() >= start && it.date.toLocalDate() < start.plusWeeks(1) && it.value.signum() > 0
    }
    fun List<Transaction>.total() = fold(BigDecimal.ZERO) { sum, it -> sum + it.value }

    val last = week(end.minusWeeks(1)).ifEmpty { return null }
    val before = week(end.minusWeeks(2))

    return WeekRecap(
        spent = last.total(),
        count = last.size,
        more = if (before.isEmpty()) null else last.total() - before.total(),
        topTag = last.filter { it.comment.isNotBlank() }
            .groupBy { it.comment.trim().lowercase() }
            .values.maxByOrNull { it.total() }
            ?.last()?.comment?.trim(),
    )
}
