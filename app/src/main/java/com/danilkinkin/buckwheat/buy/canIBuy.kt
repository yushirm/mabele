package com.danilkinkin.buckwheat.buy

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import com.danilkinkin.buckwheat.data.DayShares

/** Where the budget stands right now. */
data class MoneyNow(
    /** What's left of the whole budget. */
    val left: BigDecimal,
    /** What's left of today's amount. Negative when it's overspent. */
    val leftToday: BigDecimal,
    val today: LocalDate,
    /** The last day of the budget. */
    val finish: LocalDate,
    val shares: DayShares = DayShares(),
) {
    val daysAfterToday get() = ChronoUnit.DAYS.between(today, finish).coerceAtLeast(0)

    private val sharesAfterToday get() = shares.between(today.plusDays(1), finish)

    /** What every day after today gets, if today's amount is spent. With bigger weekends, what a weekday gets. */
    val perDay: BigDecimal
        get() = if (daysAfterToday == 0L) ZERO else
            perDay((left - leftToday.max(ZERO)).max(ZERO))

    fun perDay(amount: BigDecimal): BigDecimal = amount.divide(sharesAfterToday, 2, RoundingMode.HALF_EVEN)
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
    // The first day on which the days before it, and the day itself, have enough together
    val fitsFrom = if (perDay.signum() == 0) null else generateSequence(today.plusDays(1)) { it.plusDays(1) }
        .takeWhile { it <= finish }
        .firstOrNull { saved + perDay * shares.between(today.plusDays(1), it) >= price }

    return CanIBuy.Later(
        perDay = perDay,
        perDayAfter = perDay(left - price),
        fitsFrom = fitsFrom,
    )
}
