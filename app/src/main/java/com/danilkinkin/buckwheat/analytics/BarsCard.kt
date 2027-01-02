package com.danilkinkin.buckwheat.analytics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.TagLimits
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.data.spentOn
import com.danilkinkin.buckwheat.taglook.withEmoji
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private const val MOST_BUDGETS = 6

data class Bar(
    val label: String, val value: String, val share: Float, val isOver: Boolean = false,
    /** Shows what's in it. */
    val onClick: (() -> Unit)? = null,
)

data class UsedLimit(val tag: String, val spent: BigDecimal, val limit: BigDecimal) {
    val share get() = spent.divide(limit, 4, RoundingMode.HALF_EVEN).toFloat()
}

/** Every tag with a limit, the fullest first. */
fun usedLimits(limits: TagLimits, spends: List<Transaction>): List<UsedLimit> = limits.all.map { (key, limit) ->
    UsedLimit(
        // A limit doesn't remember how the tag was written
        tag = spends.lastOrNull { it.type == TransactionType.SPENT && it.comment.trim().equals(key, ignoreCase = true) }
            ?.comment?.trim() ?: key.replaceFirstChar { it.uppercase() },
        spent = spends.spentOn(key),
        limit = limit,
    )
}.sortedByDescending { it.share }

data class SpentADay(val budget: PastBudget, val perDay: BigDecimal)

/**
 * What the last budgets cost a day without the bills, the newest first, so a long one can be compared with a short one.
 * Only the currency of the newest. Empty with less than two, because there's nothing to compare.
 */
fun spentADay(pastBudgets: List<PastBudget>): List<SpentADay> {
    val newestFirst = pastBudgets.sortedByDescending { it.period.startDate }
    val currency = newestFirst.firstOrNull()?.currency

    return newestFirst
        .filter { it.currency == currency && it.spends.total().signum() > 0 }
        .take(MOST_BUDGETS)
        .map {
            val days = ChronoUnit.DAYS.between(it.period.startDate.toLocalDate(), it.endDate.toLocalDate()) + 1

            SpentADay(it, it.spends.total().divide(days.coerceAtLeast(1).toBigDecimal(), 2, RoundingMode.HALF_EVEN))
        }
        .takeIf { it.size > 1 }
        .orEmpty()
}

data class SpentAMonth(val month: YearMonth, val total: BigDecimal)

/**
 * What the last months cost without the bills, whatever budgets they were in. The newest first, and
 * only in [currency]. Empty with less than two, because there's nothing to compare.
 */
fun spentAMonth(
    current: List<Transaction>,
    currency: ExtendCurrency,
    pastBudgets: List<PastBudget>,
    /** Only what was spent on this one. */
    tag: String? = null,
): List<SpentAMonth> =
    (current.filter { it.type == TransactionType.SPENT } + pastBudgets.filter { it.currency == currency }.flatMap { it.spends })
        .filter { tag == null || it.comment.trim().equals(tag.trim(), ignoreCase = true) }
        .groupBy { YearMonth.from(it.date.toLocalDate()) }
        .map { (month, spends) -> SpentAMonth(month, spends.total()) }
        .filter { it.total.signum() > 0 }
        .sortedByDescending { it.month }
        .take(MOST_BUDGETS)
        .takeIf { it.size > 1 }
        .orEmpty()

/** January 2027 */
fun nameOf(month: YearMonth): String = month.format(DateTimeFormatter.ofPattern("LLLL yyyy"))

@Composable
fun SpentAMonthCard(months: List<SpentAMonth>, currency: ExtendCurrency, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val most = months.maxOf { it.total }

    BarsCard(
        title = stringResource(R.string.spent_a_month),
        bars = months.map {
            Bar(
                label = nameOf(it.month),
                value = numberFormat(context, it.total.setScale(0, RoundingMode.HALF_EVEN), currency).trim(),
                share = it.total.divide(most, 4, RoundingMode.HALF_EVEN).toFloat(),
            )
        },
        modifier = modifier,
    )
}

@Composable
fun LimitsCard(
    limits: List<UsedLimit>,
    currency: ExtendCurrency,
    modifier: Modifier = Modifier,
    title: Int = R.string.your_limits,
    onOpen: ((tag: String) -> Unit)? = null,
) {
    val context = LocalContext.current
    fun money(value: BigDecimal) = numberFormat(context, value, currency).trim()

    BarsCard(
        title = stringResource(title),
        bars = limits.map {
            Bar(
                label = withEmoji(it.tag),
                value = stringResource(R.string.spent_of, money(it.spent), money(it.limit)),
                share = it.share,
                isOver = it.spent > it.limit,
                onClick = onOpen?.let { open -> { open(it.tag) } },
            )
        },
        modifier = modifier,
    )
}

@Composable
fun SpentADayCard(budgets: List<SpentADay>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val most = budgets.maxOf { it.perDay }

    BarsCard(
        title = stringResource(R.string.spent_a_day),
        bars = budgets.map {
            Bar(
                label = datesOf(it.budget),
                value = numberFormat(
                    context, it.perDay.setScale(0, RoundingMode.HALF_EVEN), it.budget.currency,
                ).trim(),
                share = it.perDay.divide(most, 4, RoundingMode.HALF_EVEN).toFloat(),
            )
        },
        modifier = modifier,
    )
}

@Composable
fun BarsCard(title: String, bars: List<Bar>, modifier: Modifier = Modifier) = Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
) {
    Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium)
        bars.forEach { bar ->
            val color = if (bar.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

            Column(
                modifier = if (bar.onClick == null) Modifier else Modifier.clickable(
                    onClickLabel = stringResource(R.string.see_what_is_in_it), onClick = bar.onClick,
                ),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = bar.label,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = bar.value,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (bar.isOver) color else MaterialTheme.colorScheme.onSurface,
                    )
                }
                LinearProgressIndicator(
                    progress = { bar.share.coerceIn(0f, 1f) },
                    color = color,
                    trackColor = MaterialTheme.colorScheme.surface,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                )
            }
        }
    }
}
