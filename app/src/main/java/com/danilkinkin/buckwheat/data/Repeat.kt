package com.danilkinkin.buckwheat.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** How a budget starts again by itself once it ends. */
sealed interface Repeat {
    /** The last day of a budget that starts on [start]. */
    fun lastDay(start: LocalDate): LocalDate

    /** Starts on the same [day] of every month, or on the last day of a month that's too short. */
    data class Monthly(val day: Int) : Repeat {
        override fun lastDay(start: LocalDate): LocalDate {
            val month = YearMonth.from(start)
            val next = generateSequence(month) { it.plusMonths(1) }
                .map { it.atDay(day.coerceAtMost(it.lengthOfMonth())) }
                .first { it > start }

            return next.minusDays(1)
        }

        override fun toString() = "MONTHLY:$day"
    }

    /** Always lasts [count] days. */
    data class Days(val count: Int) : Repeat {
        override fun lastDay(start: LocalDate): LocalDate = start.plusDays(count - 1L)

        override fun toString() = "DAYS:$count"
    }

    /** The same kind of repeat, for a budget with other dates. */
    fun forDates(start: LocalDate, finish: LocalDate) = when (this) {
        is Monthly -> monthlyAfter(finish)
        is Days -> asLongAs(start, finish)
    }

    companion object {
        fun monthlyAfter(finish: LocalDate) = Monthly(finish.plusDays(1).dayOfMonth)

        fun asLongAs(start: LocalDate, finish: LocalDate) =
            Days(ChronoUnit.DAYS.between(start, finish).toInt() + 1)

        /** Null when it doesn't repeat. Fails on anything else that isn't a repeat. */
        fun parse(text: String?): Repeat? {
            if (text == null) return null

            val number = text.substringAfter(":").toInt()

            return when (text.substringBefore(":")) {
                "MONTHLY" -> Monthly(number.also { require(it in 1..31) })
                "DAYS" -> Days(number.also { require(it > 0) })
                else -> throw IllegalArgumentException(text)
            }
        }
    }
}
