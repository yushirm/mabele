package com.danilkinkin.buckwheat.year

import com.danilkinkin.buckwheat.analytics.SpentAMonth
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.bills.wentOff
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

private const val MOST_TAGS = 5

/** Everything in the currency you have now, whatever budgets it was in. */
data class EverySpend(
    val spends: List<Transaction>,
    /** The ones that went off. */
    val bills: List<Transaction>,
    /** The days that had a budget, up to yesterday. Today isn't over. */
    val days: Set<LocalDate>,
) {
    /** The newest first. */
    val years get() = spends.map { it.date.toLocalDate().year }.distinct().sortedDescending()
}

data class DayTotal(val date: LocalDate, val total: BigDecimal)

data class YearInMoney(
    val year: Int,
    val spent: BigDecimal,
    val count: Int,
    val bills: BigDecimal,
    /** The most expensive first. */
    val tags: List<Pair<String, BigDecimal>>,
    val biggest: Transaction,
    val dearestDay: DayTotal,
    val daysWithoutSpending: Int,
    /** In the order of the year. */
    val months: List<SpentAMonth>,
)

fun everySpend(
    current: List<Transaction>,
    setAside: List<Transaction>,
    currency: ExtendCurrency,
    start: LocalDate?,
    /** The day the current budget ended or will end. */
    finish: LocalDate?,
    pastBudgets: List<PastBudget>,
    today: LocalDate,
): EverySpend {
    val past = pastBudgets.filter { it.currency == currency }
    fun days(from: LocalDate, to: LocalDate) =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to && it < today }

    return EverySpend(
        spends = (past.flatMap { it.spends } + current.filter { it.type == TransactionType.SPENT })
            .filter { it.value.signum() > 0 },
        bills = past.flatMap { it.bills } + setAside.wentOff(today),
        // A day two budgets share still happened once
        days = (past.flatMap { days(it.period.startDate.toLocalDate(), it.endDate.toLocalDate()) } +
                (start?.let { days(it, finish ?: today) } ?: emptySequence())).toSet(),
    )
}

/** Null without a spend in that year. */
fun yearInMoney(year: Int, all: EverySpend): YearInMoney? {
    val spends = all.spends.filter { it.date.toLocalDate().year == year }.ifEmpty { return null }
    val byDay = spends.groupBy { it.date.toLocalDate() }

    return YearInMoney(
        year = year,
        spent = spends.total(),
        count = spends.size,
        bills = all.bills.filter { it.date.toLocalDate().year == year }.total(),
        tags = spends.filter { it.comment.isNotBlank() }
            .groupBy { it.comment.trim().lowercase() }
            .map { (_, these) -> these.last().comment.trim() to these.total() }
            .sortedByDescending { it.second }
            .take(MOST_TAGS),
        biggest = spends.maxBy { it.value },
        dearestDay = byDay.map { (day, these) -> DayTotal(day, these.total()) }.maxBy { it.total },
        daysWithoutSpending = all.days.count { it.year == year && it !in byDay },
        months = spends.groupBy { YearMonth.from(it.date.toLocalDate()) }
            .map { (month, these) -> SpentAMonth(month, these.total()) }
            .sortedBy { it.month },
    )
}
