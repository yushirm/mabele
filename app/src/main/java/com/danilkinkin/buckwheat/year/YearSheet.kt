package com.danilkinkin.buckwheat.year

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.analytics.Bar
import com.danilkinkin.buckwheat.analytics.BarsCard
import com.danilkinkin.buckwheat.analytics.nameOf
import com.danilkinkin.buckwheat.analytics.openSpendsIn
import com.danilkinkin.buckwheat.analytics.taggedWith
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

const val YEAR_SHEET = "year"

private const val DAY = "EEEE d MMMM"

@Composable
fun YearSheet(spendsViewModel: SpendsViewModel = hiltViewModel(), appViewModel: AppViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val current by spendsViewModel.spends.observeAsState(emptyList())
    val setAside by spendsViewModel.setAside.observeAsState(emptyList())
    val pastBudgets by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val start by spendsViewModel.startPeriodDate.observeAsState()
    val finish by spendsViewModel.finishPeriodDate.observeAsState()
    val endedEarly by spendsViewModel.finishPeriodActualDate.observeAsState()
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }

    val end = (endedEarly ?: finish)?.toLocalDate()
    val all = remember(current, setAside, pastBudgets, currency, start, end) {
        everySpend(current, setAside, currency, start?.toLocalDate(), end, pastBudgets, dayNow())
    }
    val year = picked ?: all.years.firstOrNull()
    val inMoney = remember(all, year) { year?.let { yearInMoney(it, all) } }

    fun money(amount: BigDecimal) =
        numberFormat(context, amount.setScale(0, RoundingMode.HALF_EVEN), currency).trim()

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.your_year),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 24.dp),
            )
            if (all.years.size > 1) Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // A phone fits no more, and nobody has more yet
                all.years.take(4).forEach {
                    FilterChip(selected = it == year, onClick = { picked = it }, label = { Text("$it") })
                }
            }
            if (inMoney == null) {
                Text(stringResource(R.string.found_nothing), Modifier.padding(horizontal = 8.dp))
                return@Column
            }

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.year_spent, money(inMoney.spent), inMoney.year),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    listOfNotNull(
                        if (inMoney.bills.signum() > 0) stringResource(R.string.year_bills, money(inMoney.bills)) else null,
                        pluralStringResource(
                            R.plurals.year_count, inMoney.count, inMoney.count,
                            money(inMoney.spent.divide(inMoney.count.toBigDecimal(), 2, RoundingMode.HALF_EVEN)),
                        ),
                        stringResource(
                            R.string.year_biggest,
                            money(inMoney.biggest.value),
                            inMoney.biggest.comment.trim().ifEmpty { stringResource(R.string.without_tag) },
                            dayOf(inMoney.biggest.date.toLocalDate()),
                        ),
                        stringResource(
                            R.string.year_dearest_day, dayOf(inMoney.dearestDay.date), money(inMoney.dearestDay.total),
                        ),
                        inMoney.daysWithoutSpending.takeIf { it > 0 }
                            ?.let { pluralStringResource(R.plurals.days_without_spending, it, it) },
                    ).forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                }
            }
            if (inMoney.tags.isNotEmpty()) BarsCard(
                title = stringResource(R.string.year_tags),
                bars = inMoney.tags.map { (tag, total) ->
                    Bar(
                        label = tag,
                        value = money(total),
                        share = total.divide(inMoney.tags.first().second, 4, RoundingMode.HALF_EVEN).toFloat(),
                        onClick = {
                            appViewModel.openSpendsIn(
                                tag, all.spends.taggedWith(tag).filter { it.date.toLocalDate().year == inMoney.year },
                            )
                        },
                    )
                },
            )
            if (inMoney.months.size > 1) {
                val most = inMoney.months.maxOf { it.total }

                BarsCard(
                    title = stringResource(R.string.spent_a_month),
                    bars = inMoney.months.map {
                        Bar(
                            label = it.month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault()),
                            value = money(it.total),
                            share = it.total.divide(most, 4, RoundingMode.HALF_EVEN).toFloat(),
                            onClick = {
                                appViewModel.openSpendsIn(
                                    nameOf(it.month),
                                    all.spends.filter { spend -> YearMonth.from(spend.date.toLocalDate()) == it.month },
                                )
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun dayOf(date: LocalDate) = prettyDate(date.toDate(), pattern = DAY, simplifyIfToday = false)
