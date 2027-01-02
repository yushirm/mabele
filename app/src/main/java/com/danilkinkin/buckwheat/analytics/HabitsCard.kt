package com.danilkinkin.buckwheat.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Three weeks. With less, one birthday makes Tuesday the expensive day. */
private const val ENOUGH_DAYS_FOR_WEEKDAYS = 21

/** How much more than an average day it has to cost before it's worth saying. */
private val CLEARLY_MORE = BigDecimal("1.25")

private fun Iterable<Transaction>.total() = fold(BigDecimal.ZERO) { sum, it -> sum + it.value }

/** Two weeks. One busy Saturday isn't a habit. */
private const val ENOUGH_DAYS_FOR_WEEKENDS = 14

/** Two days go well by themselves. */
private const val WORTH_A_STREAK = 3

/** The share of everything spent last time that a tag has to change by. */
private val CLEARLY_CHANGED = BigDecimal("0.1")

/** Negative when it's less than last time. */
data class TagChange(val tag: String, val more: BigDecimal)

data class Weekends(val weekend: BigDecimal, val weekday: BigDecimal)

data class ExpensiveDay(val day: DayOfWeek, val average: BigDecimal)

/** Each line is null when there's nothing to say about it. */
data class Habits(
    /** Negative when it's less than last time. */
    val moreThanLastTime: BigDecimal?,
    val daysWithoutSpending: Int?,
    val expensiveDay: ExpensiveDay?,
    /** The tag that changed most since last time. */
    val tagChange: TagChange? = null,
    /** Finished days within their own amount, up to yesterday. */
    val daysInARow: Int? = null,
    /** Only without an [expensiveDay], which says more. */
    val weekends: Weekends? = null,
) {
    val isEmpty get() = this == Habits(null, null, null)
}

/**
 * Only looks at days that are over, up to and without [until], so a morning is never compared with a whole day.
 * Leave out spends that were refunded completely: those days cost nothing.
 * [transactions] are needed for the amount each day had, and must be sorted by date.
 */
fun habitsOf(
    spends: List<Transaction>,
    currency: ExtendCurrency,
    start: LocalDate,
    until: LocalDate,
    pastBudgets: List<PastBudget>,
    transactions: List<Transaction> = emptyList(),
): Habits {
    val days = ChronoUnit.DAYS.between(start, until)
    if (days < 1) return Habits(null, null, null)

    val finished = spends.filter { it.date.toLocalDate() < until }
    val sameCurrency = pastBudgets.filter { it.currency == currency }

    val spendsLastTime = spendsLastTime(pastBudgets, currency, days)
    val lastTime = spendsLastTime?.total()

    val daysWithSpending = finished.map { it.date.toLocalDate() }.distinct().size

    // A day two budgets share still happened once
    val allDays = (datesBetween(start, until) + sameCurrency.flatMap {
        datesBetween(it.period.startDate.toLocalDate(), it.endDate.toLocalDate().plusDays(1))
    }).filter { it < until }.toSet()
    val allSpends = finished + sameCurrency.flatMap { it.spends }
    val expensiveDay = expensiveDay(allSpends, allDays)

    return Habits(
        moreThanLastTime = lastTime?.let { finished.total() - it },
        daysWithoutSpending = (days.toInt() - daysWithSpending).takeIf { it > 0 && finished.isNotEmpty() },
        expensiveDay = expensiveDay,
        tagChange = spendsLastTime?.let { tagChange(finished, it) },
        daysInARow = if (finished.isEmpty()) null else daysInARow(transactions, start, until),
        weekends = if (expensiveDay != null) null else weekends(allSpends, allDays),
    )
}

/** What the budget before this one had spent after the same number of days. Null if it didn't last that long. */
fun spendsLastTime(pastBudgets: List<PastBudget>, currency: ExtendCurrency, days: Long): List<Transaction>? =
    pastBudgets.maxByOrNull { it.period.startDate }?.takeIf {
        it.currency == currency &&
                it.spends.isNotEmpty() &&
                ChronoUnit.DAYS.between(it.period.startDate.toLocalDate(), it.endDate.toLocalDate()) + 1 >= days
    }?.let {
        val samePoint = it.period.startDate.toLocalDate().plusDays(days)
        it.spends.filter { spend -> spend.date.toLocalDate() < samePoint }
    }

private fun tagChange(now: List<Transaction>, lastTime: List<Transaction>): TagChange? {
    fun List<Transaction>.byTag() = filter { it.comment.isNotBlank() }.groupBy { it.comment.trim().lowercase() }

    val before = lastTime.byTag()
    val after = now.byTag()
    val tags = before.keys + after.keys

    // With one tag it's what the total says already
    if (tags.size < 2) return null

    return tags
        .map { TagChange(
            tag = (after[it] ?: before[it])!!.last().comment.trim(),
            more = after[it].orEmpty().total() - before[it].orEmpty().total(),
        ) }
        .maxBy { it.more.abs() }
        .takeIf { it.more.signum() != 0 && it.more.abs() >= lastTime.total() * CLEARLY_CHANGED }
}

private fun daysInARow(transactions: List<Transaction>, start: LocalDate, until: LocalDate): Int? {
    // Without an amount for the day there's nothing to stay within
    if (transactions.none { it.type == TransactionType.SET_DAILY_BUDGET }) return null

    return periodDays(transactions, start, until.minusDays(1), until, BigDecimal.ZERO)
        .asReversed()
        .takeWhile { !it.isOver }
        .size
        .takeIf { it >= WORTH_A_STREAK }
}

private fun LocalDate.isWeekend() = dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY

private fun weekends(spends: List<Transaction>, days: Set<LocalDate>): Weekends? {
    if (days.size < ENOUGH_DAYS_FOR_WEEKENDS) return null

    fun average(isWeekend: Boolean): BigDecimal {
        val these = days.filter { it.isWeekend() == isWeekend }.toSet()

        return spends.filter { it.date.toLocalDate() in these }.total()
            .divide(these.size.coerceAtLeast(1).toBigDecimal(), 2, RoundingMode.HALF_EVEN)
    }

    val (weekend, weekday) = average(true) to average(false)
    val (more, less) = weekend.max(weekday) to weekend.min(weekday)

    return Weekends(weekend, weekday).takeIf { more.signum() > 0 && more >= less * CLEARLY_MORE }
}

private fun datesBetween(start: LocalDate, until: LocalDate): List<LocalDate> =
    (0 until ChronoUnit.DAYS.between(start, until)).map { start.plusDays(it) }

private fun expensiveDay(spends: List<Transaction>, days: Set<LocalDate>): ExpensiveDay? {
    if (days.size < ENOUGH_DAYS_FOR_WEEKDAYS) return null

    fun perDay(total: BigDecimal, count: Int) = total.divide(count.toBigDecimal(), 2, RoundingMode.HALF_EVEN)

    val byDay = spends.filter { it.date.toLocalDate() in days }.groupBy { it.date.toLocalDate().dayOfWeek }
    val average = perDay(byDay.values.flatten().total(), days.size)

    return days.groupingBy { it.dayOfWeek }.eachCount()
        .map { (day, count) -> ExpensiveDay(day, perDay(byDay[day].orEmpty().total(), count)) }
        .maxByOrNull { it.average }
        ?.takeIf { it.average.signum() > 0 && it.average >= average * CLEARLY_MORE }
}

@Composable
fun HabitsCard(habits: Habits, currency: ExtendCurrency, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    fun money(value: BigDecimal) =
        numberFormat(context, value.setScale(0, RoundingMode.HALF_EVEN), currency).trim()

    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOfNotNull(
                habits.moreThanLastTime?.let {
                    when (it.setScale(0, RoundingMode.HALF_EVEN).signum()) {
                        0 -> stringResource(R.string.last_time_same)
                        1 -> stringResource(R.string.last_time_more, money(it))
                        else -> stringResource(R.string.last_time_less, money(it.abs()))
                    }
                },
                habits.tagChange?.let {
                    stringResource(
                        if (it.more.signum() > 0) R.string.tag_more else R.string.tag_less, money(it.more.abs()), it.tag,
                    )
                },
                habits.daysInARow?.let { stringResource(R.string.days_in_a_row, it) },
                habits.weekends?.let { stringResource(R.string.weekends, money(it.weekend), money(it.weekday)) },
                habits.daysWithoutSpending?.let { pluralStringResource(R.plurals.days_without_spending, it, it) },
                habits.expensiveDay?.let {
                    stringResource(
                        R.string.expensive_day,
                        it.day.getDisplayName(TextStyle.FULL, Locale.getDefault()),
                        money(it.average),
                    )
                },
            ).forEach { Text(text = it, style = MaterialTheme.typography.titleMedium) }
        }
    }
}
