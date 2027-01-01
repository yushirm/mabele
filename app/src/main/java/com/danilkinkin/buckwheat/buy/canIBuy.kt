package com.danilkinkin.buckwheat.buy

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Where the budget stands right now. */
data class MoneyNow(
    /** What's left of the whole budget. */
    val left: BigDecimal,
    /** What's left of today's amount. Negative when it's overspent. */
    val leftToday: BigDecimal,
    val today: LocalDate,
    /** The last day of the budget. */
    val finish: LocalDate,
) {
    val daysAfterToday get() = ChronoUnit.DAYS.between(today, finish).coerceAtLeast(0)

    /** What every day after today gets, if today's amount is spent. */
    val perDay: BigDecimal
        get() = if (daysAfterToday == 0L) ZERO else
            (left - leftToday.max(ZERO)).max(ZERO).divide(daysAfterToday.toBigDecimal(), 2, RoundingMode.HALF_EVEN)
}

private val ZERO = BigDecimal("0.00")

sealed interface CanIBuy {
    /** It fits in what's left for today, so nothing else changes. */
    data class Today(val leftToday: BigDecimal) : CanIBuy

    /** There's enough, but it comes off the days after today. */
    data class Later(
        val perDay: BigDecimal,
        val perDayAfter: BigDecimal,
        /** When it would fit without that, if nothing at all is spent until then. Null when it never does. */
        val fitsFrom: LocalDate?,
    ) : CanIBuy

    data class No(val short: BigDecimal) : CanIBuy
}

/** Only looks. Nothing in the budget changes until the spend is logged. */
fun MoneyNow.canIBuy(price: BigDecimal): CanIBuy {
    if (price > left) return CanIBuy.No(price - left)

    // On the last day, everything that's left is for today
    val forToday = if (daysAfterToday == 0L) left else leftToday
    if (price <= forToday) return CanIBuy.Today(forToday - price)

    val saved = leftToday.max(ZERO)
    val waiting = if (perDay.signum() == 0) null else
        (price - saved).divide(perDay, 0, RoundingMode.CEILING).toLong().takeIf { it <= daysAfterToday }

    return CanIBuy.Later(
        perDay = perDay,
        perDayAfter = (left - price).divide(daysAfterToday.toBigDecimal(), 2, RoundingMode.HALF_EVEN),
        fitsFrom = waiting?.let { today.plusDays(it) },
    )
}
