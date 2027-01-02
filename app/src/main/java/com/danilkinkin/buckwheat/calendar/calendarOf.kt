package com.danilkinkin.buckwheat.calendar

import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

/** One day with everything that happened, or that will. */
data class CalendarDay(
    val date: LocalDate,
    val spends: List<Transaction> = emptyList(),
    val bills: List<Transaction> = emptyList(),
    val moneyIn: List<Transaction> = emptyList(),
) {
    val spent: BigDecimal get() = spends.total()
    val isEmpty get() = spends.isEmpty() && bills.isEmpty() && moneyIn.isEmpty()
}

/** Every day of the month, whatever budget it was in. */
fun calendarOf(
    month: YearMonth,
    spends: List<Transaction>,
    bills: List<Transaction>,
    moneyIn: List<Transaction>,
): List<CalendarDay> {
    fun List<Transaction>.byDay() = groupBy { it.date.toLocalDate() }
    val (spendsByDay, billsByDay, moneyInByDay) = listOf(spends.byDay(), bills.byDay(), moneyIn.byDay())

    return (1..month.lengthOfMonth()).map { month.atDay(it) }.map {
        CalendarDay(it, spendsByDay[it].orEmpty(), billsByDay[it].orEmpty(), moneyInByDay[it].orEmpty())
    }
}

/** What was spent in a month, and in the same one a year before. */
data class MonthNextTo(val now: BigDecimal, val before: BigDecimal, /** Up to this day, in a month that isn't over. */ val upTo: Int?)

/** Null when nothing was spent in that month last year, because then there's nothing to compare with. */
fun sameMonthLastYear(month: YearMonth, spends: List<Transaction>, today: LocalDate): MonthNextTo? {
    val upTo = today.dayOfMonth.takeIf { YearMonth.from(today) == month && it < month.lengthOfMonth() }
    fun spentIn(month: YearMonth) = spends.map { it to it.date.toLocalDate() }
        .filter { (_, day) -> YearMonth.from(day) == month }
    val before = spentIn(month.minusYears(1)).ifEmpty { return null }

    return MonthNextTo(
        now = spentIn(month).map { it.first }.total(),
        // Half a month next to a whole one always looks good
        before = before.filter { (_, day) -> upTo == null || day.dayOfMonth <= upTo }.map { it.first }.total(),
        upTo = upTo,
    )
}
