package com.danilkinkin.buckwheat.analytics

import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.bills.BILLS_SHEET
import com.danilkinkin.buckwheat.bills.BillsCard
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.bills.wentOff
import com.danilkinkin.buckwheat.budgets.nameOf
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.TagLimits
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.withoutFullRefunds
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.analytics.categoriesChart.CategoriesChartCard
import com.danilkinkin.buckwheat.data.isInWeekOf
import com.danilkinkin.buckwheat.groups.GroupsCard
import com.danilkinkin.buckwheat.groups.totalsOf
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.wallet.DaysLeftCard
import com.danilkinkin.buckwheat.wallet.rememberExportCSV
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

const val ANALYTICS_SHEET = "finishPeriod"

data class Size(val width: Dp, val height: Dp)

/** A whole month stays a whole month, also when that one has more days or fewer. */
fun daysOfTheSameLength(start: LocalDate, finish: LocalDate, today: LocalDate): Long {
    val isMonth = start.plusMonths(1).minusDays(1) == finish

    return if (isMonth) ChronoUnit.DAYS.between(today, today.plusMonths(1)) else ChronoUnit.DAYS.between(start, finish) + 1
}

@Composable
fun Analytics(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
    activityResultRegistryOwner: ActivityResultRegistryOwner? = null,
    onCreateNewPeriod: () -> Unit = {},
    onClose: () -> Unit = {},
) {
    val periodFinished by spendsViewModel.periodFinished.observeAsState(false)
    val transactions by spendsViewModel.transactions.observeAsState(emptyList())
    val allSpends by spendsViewModel.spends.observeAsState(emptyList())
    val spends = allSpends.withoutFullRefunds()
    val topUps by spendsViewModel.topUps.observeAsState(emptyList())
    val pastBudgets by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val setAside by spendsViewModel.setAside.observeAsState(emptyList())
    val kept by spendsViewModel.kept.observeAsState(emptyList())
    val parked by spendsViewModel.parked.observeAsState(emptyList())
    val isTracking by spendsViewModel.isJustTracking.observeAsState(false)
    val noSpendTarget by spendsViewModel.noSpendTarget.observeAsState()
    val weekLimits by spendsViewModel.weekLimits.observeAsState(TagLimits())
    val limits by spendsViewModel.tagLimits.observeAsState(TagLimits())
    val groups by spendsViewModel.tagGroups.observeAsState(emptyList())
    val cards by appViewModel.summaryCards.observeAsState(ALL_CARDS)
    val wholeBudget = spendsViewModel.budget.value!!
    val scrollState = rememberScrollState()

    val finishPeriodActualDate by spendsViewModel.finishPeriodActualDate.observeAsState(null)

    // Need to hide calendar after migration to transactions,
    // because after migration can't restore some transactions like INCOME & SET_DAILY_BUDGET
    val afterMigrationToTransactions =
        remember(transactions) { mutableStateOf(transactions.none { it.type == TransactionType.INCOME }) }


    val withoutTag = stringResource(R.string.without_tag)
    val withoutGroup = stringResource(R.string.groups_rest)

    fun openTag(tag: String, of: List<Transaction> = spends) =
        appViewModel.openSpendsIn(tag.ifEmpty { withoutTag }, of.taggedWith(tag))

    // Like last time, without typing it again
    val again by produceState<BigDecimal?>(null, periodFinished, wholeBudget) {
        value = if (!periodFinished || isTracking) null else spendsViewModel.amountToRepeat().takeIf { it.signum() > 0 }
    }

    val navigationBarHeight =
        LocalWindowInsets.current.calculateBottomPadding().coerceAtLeast(16.dp)

    Surface(Modifier.height(IntrinsicSize.Min)) {
        Column {
            if (!periodFinished) {
                MiddlePeriodAnalyticsHeader(
                    onClose = onClose,
                )
            }
            Column(
                modifier = Modifier.verticalScroll(scrollState)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (periodFinished) {
                        FinishedPeriodHeader(
                            scrollState = scrollState,
                            hasSpends = spends.isNotEmpty(),
                        )
                    }
                    Column(Modifier.fillMaxWidth()) {
                        if (isTracking) TrackingCard(
                            spent = allSpends.total() + setAside.wentOff(dayNow()).total(),
                            cameIn = topUps.total(),
                            start = spendsViewModel.startPeriodDate.value!!.toLocalDate(),
                            until = minOf(dayNow(), spendsViewModel.finishPeriodDate.value!!.toLocalDate()),
                            currency = spendsViewModel.currency.value!!,
                        ) else WholeBudgetCard(
                            budget = wholeBudget,
                            currency = spendsViewModel.currency.value!!,
                            startDate = spendsViewModel.startPeriodDate.value!!,
                            finishDate = spendsViewModel.finishPeriodDate.value!!,
                            actualFinishDate = finishPeriodActualDate,
                            topUps = topUps,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        if (setAside.isNotEmpty()) {
                            BillsCard(
                                setAside = setAside,
                                currency = spendsViewModel.currency.value!!,
                                today = dayNow(),
                                onClick = if (periodFinished) null else ({ appViewModel.openSheet(PathState(BILLS_SHEET)) }),
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                        if (spends.isNotEmpty()) {
                            if (!isTracking) Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                            ) {
                                RestAndSpentBudgetCard(modifier = Modifier.weight(1f))
                                Spacer(modifier = Modifier.width(16.dp))
                                if (periodFinished) {
                                    FillCircleStub()
                                } else {
                                    DaysLeftCard(
                                        startDate = spendsViewModel.startPeriodDate.value!!,
                                        finishDate = spendsViewModel.finishPeriodDate.value!!,
                                    )
                                }
                            }
                            val start = spendsViewModel.startPeriodDate.value!!.toLocalDate()
                            val lastDay = (finishPeriodActualDate ?: spendsViewModel.finishPeriodDate.value!!).toLocalDate()
                            val until = if (periodFinished) lastDay.plusDays(1) else dayNow()

                            cards.filter { it.isShown }.forEach {
                                key(it.card) {
                                    when (it.card) {
                                        SummaryCard.PACE -> {
                                            val (spread, daily) = spends.partition { it.isSpread }
                                            val (today, before) = daily.partition { it.date.toLocalDate() >= dayNow() }
                                            val pace = if (periodFinished || isTracking) null else paceOf(
                                                // The bills and what was spread have their own money, whatever the other days cost
                                                budget = wholeBudget - setAside.total() - kept.total() - spread.total(),
                                                spentBeforeToday = before.fold(BigDecimal.ZERO) { sum, it -> sum + it.value },
                                                spentToday = today.fold(BigDecimal.ZERO) { sum, it -> sum + it.value },
                                                start = spendsViewModel.startPeriodDate.value!!.toLocalDate(),
                                                finish = spendsViewModel.finishPeriodDate.value!!.toLocalDate(),
                                                today = dayNow(),
                                            )
                                            if (pace != null) {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                PaceCard(pace, spendsViewModel.currency.value!!)
                                            }
                                        }
                                        SummaryCard.NO_SPEND -> {
                                            noSpendTarget?.let {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                NoSpendCard(
                                                    noSpendDays(
                                                        target = it,
                                                        spends = spends,
                                                        start = spendsViewModel.startPeriodDate.value!!.toLocalDate(),
                                                        lastDay = lastDay,
                                                        today = if (periodFinished) lastDay.plusDays(1) else dayNow(),
                                                    )
                                                )
                                            }
                                        }
                                        SummaryCard.HABITS -> {
                                            val habits = habitsOf(
                                                spends = spends,
                                                currency = spendsViewModel.currency.value!!,
                                                start = spendsViewModel.startPeriodDate.value!!.toLocalDate(),
                                                until = if (periodFinished) lastDay.plusDays(1) else dayNow(),
                                                pastBudgets = pastBudgets,
                                                transactions = transactions,
                                            )
                                            if (!habits.isEmpty) {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                HabitsCard(habits, spendsViewModel.currency.value!!)
                                            }
                                        }
                                        SummaryCard.TAGS_LAST_TIME -> {
                                            val tagsNextTo = remember(spends, pastBudgets, until) {
                                                tagsNextTo(
                                                    now = spends.filter { it.date.toLocalDate() < until },
                                                    before = spendsLastTime(
                                                        pastBudgets, spendsViewModel.currency.value!!, ChronoUnit.DAYS.between(start, until),
                                                    ).orEmpty(),
                                                )
                                            }
                                            if (tagsNextTo.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                TagsNextToCard(R.string.tags_last_time, tagsNextTo, spendsViewModel.currency.value!!, onOpen = { openTag(it) })
                                            }
                                        }
                                        SummaryCard.GROUPS -> {
                                            val inGroups = remember(groups, spends) { totalsOf(groups, spends) }
                                            if (inGroups.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                GroupsCard(inGroups, spendsViewModel.currency.value!!) { name ->
                                                    val group = groups.find { it.name == name }

                                                    appViewModel.openSpendsIn(
                                                        name ?: withoutGroup,
                                                        spends.filter { if (group != null) it.comment in group else groups.none { other -> it.comment in other } },
                                                    )
                                                }
                                            }
                                        }
                                        SummaryCard.PARTS_OF_DAY -> {
                                            val partsOfDay = remember(spends, pastBudgets) {
                                                partsOfDay(
                                                    spends + pastBudgets
                                                        .filter { it.currency == spendsViewModel.currency.value!! }
                                                        .flatMap { it.spends }
                                                )
                                            }
                                            if (partsOfDay.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                PartsOfDayCard(partsOfDay)
                                            }
                                        }
                                        SummaryCard.LIMITS -> {
                                            val usedLimits = remember(limits, allSpends) { usedLimits(limits, allSpends) }
                                            if (usedLimits.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                LimitsCard(usedLimits, spendsViewModel.currency.value!!, onOpen = { openTag(it) })
                                            }
                                            val spendsThisWeek = remember(allSpends, pastBudgets) {
                                                val sameCurrency = pastBudgets.filter { it.currency == spendsViewModel.currency.value!! }
                                                (sameCurrency.flatMap { it.spends } + allSpends).filter { isInWeekOf(dayNow(), it) }
                                            }
                                            val thisWeek = remember(weekLimits, spendsThisWeek) { usedLimits(weekLimits, spendsThisWeek) }
                                            if (thisWeek.isNotEmpty() && !periodFinished) {
                                                Spacer(modifier = Modifier.height(16.dp))
                                                LimitsCard(
                                                    thisWeek, spendsViewModel.currency.value!!, title = R.string.your_limits_week,
                                                    onOpen = { openTag(it, spendsThisWeek) },
                                                )
                                            }
                                        }
                                        SummaryCard.SMALLEST_AND_BIGGEST -> {
                                            Spacer(modifier = Modifier.height(16.dp))
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(IntrinsicSize.Min),
                                            ) {
                                                MinMaxSpentCard(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight(),
                                                    isMin = true,
                                                    spends = spends,
                                                    currency = spendsViewModel.currency.value!!,
                                                )
                                                Spacer(modifier = Modifier.width(16.dp))
                                                MinMaxSpentCard(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight(),
                                                    isMin = false,
                                                    spends = spends,
                                                    currency = spendsViewModel.currency.value!!,
                                                )
                                            }
                                        }
                                        SummaryCard.COUNT -> {
                                            Spacer(modifier = Modifier.height(16.dp))
                                            SpendsCountCard(
                                                modifier = Modifier.fillMaxWidth(),
                                                count = spends.size,
                                                onClick = { appViewModel.openSheet(PathState(VIEWER_HISTORY_SHEET)) },
                                            )
                                        }
                                        SummaryCard.DAYS -> {
                                            if (!afterMigrationToTransactions.value && !isTracking) {
                                                Spacer(modifier = Modifier.height(36.dp))
                                                SpendsCalendar(
                                                    modifier = Modifier.zIndex(-1f),
                                                    budget = wholeBudget,
                                                    transactions = transactions,
                                                    startDate = spendsViewModel.startPeriodDate.value!!,
                                                    finishDate = spendsViewModel.finishPeriodDate.value!!,
                                                    actualFinishDate = finishPeriodActualDate,
                                                    currency = spendsViewModel.currency.value!!,
                                                )
                                            }
                                        }
                                        SummaryCard.CHART -> {
                                            Spacer(modifier = Modifier.height(36.dp))
                                            CategoriesChartCard(
                                                modifier = Modifier.fillMaxWidth(),
                                                spends = spends,
                                                currency = spendsViewModel.currency.value!!,
                                                onOpen = { openTag(it) },
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }

                if (spends.isNotEmpty()) {
                    val exportCSVLaunch = rememberExportCSV(
                        activityResultRegistryOwner = activityResultRegistryOwner
                    )

                    ButtonRow(
                        icon = painterResource(R.drawable.ic_photo),
                        text = stringResource(R.string.picture),
                        onClick = { appViewModel.openSheet(PathState(SUMMARY_PICTURE_SHEET)) },
                    )
                    ButtonRow(
                        icon = painterResource(R.drawable.ic_edit),
                        text = stringResource(R.string.summary_cards),
                        onClick = { appViewModel.openSheet(PathState(SUMMARY_CARDS_SHEET)) },
                    )
                    ButtonRow(
                        icon = painterResource(R.drawable.ic_file_download),
                        text = stringResource(R.string.export_to_csv),
                        onClick = { exportCSVLaunch() },
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                }

                if (periodFinished) {
                    Spacer(
                        Modifier
                            .height(60.dp + navigationBarHeight + 56.dp * (parked.size + if (again == null) 0 else 1))
                            .fillMaxWidth()
                    )
                }
            }
        }


        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = navigationBarHeight),
            contentAlignment = Alignment.BottomCenter,
        ) {
            if (periodFinished) Column {
                parked.forEach {
                    FilledTonalButton(
                        onClick = {
                            spendsViewModel.closeAndGoTo(it.id) { onClose() }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .heightIn(48.dp),
                    ) { Text(stringResource(R.string.budgets_go_to, nameOf(it.name))) }
                }
                again?.let { amount ->
                    val days = daysOfTheSameLength(
                        spendsViewModel.startPeriodDate.value!!.toLocalDate(),
                        spendsViewModel.finishPeriodDate.value!!.toLocalDate(),
                        dayNow(),
                    )

                    FilledTonalButton(
                        onClick = {
                            spendsViewModel.setBudget(amount, dayNow().plusDays(days - 1).toDate())
                            onClose()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .heightIn(48.dp),
                    ) {
                        Text(
                            pluralStringResource(
                                R.plurals.start_again, days.toInt(),
                                numberFormat(LocalContext.current, amount, spendsViewModel.currency.value!!).trim(),
                                days.toInt(),
                            )
                        )
                    }
                }
                Button(modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(60.dp)
                    .padding(horizontal = 16.dp),
                    onClick = {
                        onCreateNewPeriod()
                        onClose()
                    }) {
                    Text(
                        text = stringResource(R.string.new_period_title),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_forward),
                        contentDescription = null,
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun Preview() {
    BuckwheatTheme {
        Analytics()
    }
}
