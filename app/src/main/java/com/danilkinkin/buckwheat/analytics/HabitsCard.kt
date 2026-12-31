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

data class ExpensiveDay(val day: DayOfWeek, val average: BigDecimal)

/** Each line is null when there's nothing to say about it. */
data class Habits(
    /** Negative when it's less than last time. */
    val moreThanLastTime: BigDecimal?,
    val daysWithoutSpending: Int?,
    val expensiveDay: ExpensiveDay?,
) {
    val isEmpty = moreThanLastTime == null && daysWithoutSpending == null && expensiveDay == null
}

/**
 * Only looks at days that are over, up to and without [until], so a morning is never compared with a whole day.
 * Leave out spends that were refunded completely: those days cost nothing.
 */
fun habitsOf(
    spends: List<Transaction>,
    currency: ExtendCurrency,
    start: LocalDate,
    until: LocalDate,
    pastBudgets: List<PastBudget>,
): Habits {
    val days = ChronoUnit.DAYS.between(start, until)
    if (days < 1) return Habits(null, null, null)

    val finished = spends.filter { it.date.toLocalDate() < until }
    val sameCurrency = pastBudgets.filter { it.currency == currency }

    // Only the one right before this, and only if it lasted this long
    val last = pastBudgets.maxByOrNull { it.period.startDate }?.takeIf {
        it.currency == currency &&
                it.spends.isNotEmpty() &&
                ChronoUnit.DAYS.between(it.period.startDate.toLocalDate(), it.endDate.toLocalDate()) + 1 >= days
    }
    val lastTime = last?.let {
        val samePoint = it.period.startDate.toLocalDate().plusDays(days)
        it.spends.filter { spend -> spend.date.toLocalDate() < samePoint }.total()
    }

    val daysWithSpending = finished.map { it.date.toLocalDate() }.distinct().size

    return Habits(
        moreThanLastTime = lastTime?.let { finished.total() - it },
        daysWithoutSpending = (days.toInt() - daysWithSpending).takeIf { it > 0 && finished.isNotEmpty() },
        expensiveDay = expensiveDay(
            spends = finished + sameCurrency.flatMap { it.spends },
            // A day two budgets share still happened once
            days = (datesBetween(start, until) + sameCurrency.flatMap {
                datesBetween(it.period.startDate.toLocalDate(), it.endDate.toLocalDate().plusDays(1))
            }).filter { it < until }.toSet(),
        ),
    )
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
