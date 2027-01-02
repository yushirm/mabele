package com.danilkinkin.buckwheat.analytics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.data.DayShares
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

const val WHOLE_PERIOD_SHEET = "wholePeriod"

/** One day of the budget. [spent] is null for a day that's still to come. */
data class PeriodDay(val date: LocalDate, val allowance: BigDecimal, val spent: BigDecimal?) {
    val isOver get() = spent != null && spent > allowance
}

/**
 * Every day from [start] to [finish]. [transactions] must be sorted by date.
 * [comingAllowance] is what each day after today gets for one share, if nothing more is spent today.
 */
fun periodDays(
    transactions: List<Transaction>,
    start: LocalDate,
    finish: LocalDate,
    today: LocalDate,
    comingAllowance: BigDecimal,
    shares: DayShares = DayShares(),
): List<PeriodDay> {
    val days = groupByDay(transactions)
    // A day the app wasn't opened has no amount of its own, so it keeps the one before it
    var allowance = BigDecimal.ZERO

    return generateSequence(start) { it.plusDays(1) }
        .takeWhile { it <= finish }
        .map {
            if (it > today) return@map PeriodDay(
                date = it,
                allowance = if (shares.isEven) comingAllowance else
                    (comingAllowance * shares.of(it)).setScale(2, RoundingMode.HALF_EVEN),
                spent = null,
            )

            allowance = days[it]?.budget ?: allowance
            PeriodDay(it, allowance, days[it]?.spending ?: BigDecimal.ZERO)
        }
        .toList()
}

@Composable
fun WholePeriod(spendsViewModel: SpendsViewModel = hiltViewModel()) {
    val transactions by spendsViewModel.transactions.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val start by spendsViewModel.startPeriodDate.observeAsState()
    val finish by spendsViewModel.finishPeriodDate.observeAsState()
    val today = dayNow()
    val shares by spendsViewModel.dayShares.observeAsState(DayShares())
    val isTracking by spendsViewModel.isJustTracking.observeAsState(false)
    var comingAllowance by remember { mutableStateOf<BigDecimal?>(null) }

    LaunchedEffect(transactions, finish, shares) {
        if (finish != null) comingAllowance = spendsViewModel.dailyAmountAfterToday()
    }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
        ) {
            Text(
                text = stringResource(R.string.whole_period),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )

            // Half loaded amounts would be wrong amounts
            val coming = comingAllowance
            if (coming != null && start != null && finish != null && transactions.isNotEmpty()) {
                PeriodDays(
                    days = periodDays(
                        transactions, start!!.toLocalDate(), finish!!.toLocalDate(), today, coming, shares,
                    ).filter { !isTracking || it.date <= today },
                    today = today,
                    currency = currency,
                    isTracking = isTracking,
                )
            }
        }
    }
}

@Composable
fun PeriodDays(
    days: List<PeriodDay>,
    today: LocalDate,
    currency: ExtendCurrency,
    /** Without a budget there's only what a day cost. */
    isTracking: Boolean = false,
) {
    val context = LocalContext.current
    val state = rememberLazyListState(
        // Two days before today stay in sight
        initialFirstVisibleItemIndex = (days.indexOfFirst { it.date == today } - 2).coerceAtLeast(0),
    )
    fun money(value: BigDecimal) =
        numberFormat(context, value.setScale(0, RoundingMode.HALF_EVEN), currency).trim()

    LazyColumn(state = state) {
        items(days, key = { it.date.toString() }) { day ->
            // The first of the coming days
            if (day.date == today.plusDays(1)) Text(
                text = stringResource(R.string.coming_days),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp),
            )
            Column(Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) {
                val color = when {
                    day.isOver && !isTracking -> MaterialTheme.colorScheme.error
                    day.spent == null -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Row {
                    Text(
                        text = prettyDate(day.date.toDate(), pattern = "EEE d MMM", simplifyIfToday = true),
                        color = color,
                        fontWeight = if (day.date == today) FontWeight.Bold else null,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (day.spent == null) {
                            money(day.allowance)
                        } else if (isTracking) {
                            money(day.spent)
                        } else {
                            stringResource(R.string.spent_of, money(day.spent), money(day.allowance))
                        },
                        color = color,
                        fontWeight = if (day.date == today) FontWeight.Bold else null,
                    )
                }
                if (day.spent != null && !isTracking) LinearProgressIndicator(
                    progress = {
                        if (day.allowance.signum() <= 0) {
                            if (day.spent.signum() > 0) 1f else 0f
                        } else {
                            day.spent.divide(day.allowance, 2, RoundingMode.HALF_EVEN).toFloat().coerceIn(0f, 1f)
                        }
                    },
                    color = if (day.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .height(4.dp),
                )
            }
        }
        item {
            Spacer(
                Modifier.height(LocalWindowInsets.current.calculateBottomPadding().coerceAtLeast(16.dp))
            )
        }
    }
}
