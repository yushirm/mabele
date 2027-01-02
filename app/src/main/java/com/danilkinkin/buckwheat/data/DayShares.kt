package com.danilkinkin.buckwheat.data

import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate

/** How the money is divided over the days. A weekday is one share, and a Saturday or Sunday can be more. */
data class DayShares(val weekend: BigDecimal = BigDecimal.ONE) {
    val isEven get() = weekend.compareTo(BigDecimal.ONE) == 0

    fun of(day: LocalDate): BigDecimal =
        if (day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY) weekend else BigDecimal.ONE

    /** Every day from [from] to [to], both included. Zero when there are none. */
    fun between(from: LocalDate, to: LocalDate): BigDecimal = generateSequence(from) { it.plusDays(1) }
        .takeWhile { it <= to }
        .fold(BigDecimal.ZERO) { sum, it -> sum + of(it) }

    companion object {
        /** What can be picked. */
        val CHOICES = listOf("1", "1.5", "2", "3").map { it.toBigDecimal() }

        fun read(text: String?) = DayShares(
            text?.toBigDecimal()?.also { require(it >= BigDecimal.ONE) } ?: BigDecimal.ONE
        )
    }
}
