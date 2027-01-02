package com.danilkinkin.buckwheat.buy

import java.math.BigDecimal
import java.math.RoundingMode

private const val HOURS_IN_A_WORKING_DAY = 8

/** How long you work for something. Days are working days. */
data class WorkTime(val days: Int, val hours: Int, val minutes: Int)

/** Rounded up to a minute. From a day on, the minutes are left out and it's rounded to an hour. */
fun workTime(price: BigDecimal, hourlyPay: BigDecimal): WorkTime {
    // Someone will type 1 cent an hour
    val minutes = (price * BigDecimal(60)).divide(hourlyPay, 0, RoundingMode.CEILING)
        .min(BigDecimal(Int.MAX_VALUE - 60)).toInt()

    if (minutes < HOURS_IN_A_WORKING_DAY * 60) return WorkTime(0, minutes / 60, minutes % 60)

    val hours = (minutes + 30) / 60

    return WorkTime(hours / HOURS_IN_A_WORKING_DAY, hours % HOURS_IN_A_WORKING_DAY, 0)
}
