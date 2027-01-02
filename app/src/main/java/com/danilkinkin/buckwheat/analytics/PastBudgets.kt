package com.danilkinkin.buckwheat.analytics

import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.analytics.categoriesChart.CategoriesChartCard
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.bills.BillsCard
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.withoutFullRefunds
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.isSameDay
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.wallet.rememberExportCSV
import com.danilkinkin.buckwheat.year.YEAR_SHEET

const val PAST_BUDGETS_SHEET = "pastBudgets"
const val PAST_BUDGET_SHEET = "pastBudget"

/** Key for passing a [PastBudget] to a sheet. */
const val PAST_BUDGET_ARG = "pastBudget"

@Composable
fun PastBudgets(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
    onClose: () -> Unit = {},
) {
    val context = LocalContext.current
    val pastBudgets by spendsViewModel.pastBudgets.observeAsState(emptyList())

    val current by spendsViewModel.spends.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())

    PastBudgetsLayout(title = stringResource(R.string.past_budgets), onClose = onClose) {
        val spentADay = remember(pastBudgets) { spentADay(pastBudgets) }
        val spentAMonth = remember(current, currency, pastBudgets) { spentAMonth(current, currency, pastBudgets) }
        ButtonRow(
            icon = painterResource(R.drawable.ic_analytics),
            text = stringResource(R.string.your_year),
            onClick = { appViewModel.openSheet(PathState(YEAR_SHEET)) },
        )
        if (spentAMonth.isNotEmpty()) {
            SpentAMonthCard(spentAMonth, currency, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        if (spentADay.isNotEmpty()) SpentADayCard(spentADay, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

        pastBudgets.forEach { budget ->
            ButtonRow(
                icon = painterResource(R.drawable.ic_calendar),
                text = datesOf(budget),
                description = numberFormat(context, budget.spent, budget.currency).trim().let {
                    if (budget.isJustTracked) stringResource(R.string.past_tracked, it) else stringResource(
                        R.string.past_budget_spent,
                        it,
                        numberFormat(context, budget.period.amount, budget.currency).trim(),
                    )
                },
                onClick = {
                    appViewModel.openSheet(
                        PathState(PAST_BUDGET_SHEET, mapOf(PAST_BUDGET_ARG to budget))
                    )
                },
            )
        }
    }
}

@Composable
fun PastBudgetDetails(
    budget: PastBudget,
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
    activityResultRegistryOwner: ActivityResultRegistryOwner? = null,
    onClose: () -> Unit = {},
) {
    val period = budget.period
    val currency = budget.currency
    val spends = budget.spends.withoutFullRefunds()
    val pastBudgets by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val withoutTag = stringResource(R.string.without_tag)
    var isDeleting by remember { mutableStateOf(false) }

    PastBudgetsLayout(title = datesOf(budget), onClose = onClose) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            if (budget.isJustTracked) TrackingCard(
                spent = budget.spent,
                cameIn = budget.topUps.total(),
                start = period.startDate.toLocalDate(),
                until = budget.endDate.toLocalDate(),
                currency = currency,
            ) else WholeBudgetCard(
                budget = period.amount,
                currency = currency,
                startDate = period.startDate,
                finishDate = period.finishDate,
                actualFinishDate = period.actualFinishDate,
                topUps = budget.topUps,
            )
            Spacer(Modifier.height(16.dp))
            if (budget.bills.isNotEmpty()) {
                BillsCard(budget.bills, currency, dayNow())
                Spacer(Modifier.height(16.dp))
            }
            if (spends.isEmpty()) {
                Text(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    text = stringResource(R.string.period_summary_no_spends_title),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
            } else {
                if (!budget.isJustTracked) {
                    SpendsBudgetCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        budget = period.amount,
                        spend = budget.spent,
                        currency = currency,
                    )
                    Spacer(Modifier.height(16.dp))
                }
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
                        currency = currency,
                    )
                    Spacer(Modifier.width(16.dp))
                    MinMaxSpentCard(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        isMin = false,
                        spends = spends,
                        currency = currency,
                    )
                }
                Spacer(Modifier.height(16.dp))
                SpendsCountCard(
                    modifier = Modifier.fillMaxWidth(),
                    count = spends.size,
                    onClick = {
                        appViewModel.openSheet(
                            PathState(VIEWER_HISTORY_SHEET, mapOf(PAST_BUDGET_ARG to budget))
                        )
                    },
                )
                if (!budget.isJustTracked) {
                    Spacer(Modifier.height(36.dp))
                    SpendsCalendar(
                        budget = period.amount,
                        transactions = budget.transactionsByDate,
                        startDate = period.startDate,
                        finishDate = period.finishDate,
                        actualFinishDate = period.actualFinishDate,
                        currency = currency,
                    )
                }
                Spacer(Modifier.height(36.dp))
                CategoriesChartCard(
                    modifier = Modifier.fillMaxWidth(),
                    spends = spends,
                    currency = currency,
                    onOpen = { appViewModel.openSpendsIn(it.ifEmpty { withoutTag }, spends.taggedWith(it)) },
                )
                Spacer(Modifier.height(16.dp))
                val tagsNextTo = remember(budget, pastBudgets) {
                    tagsNextTo(spends, pastBudgets.before(budget)?.spends.orEmpty())
                }
                if (tagsNextTo.isNotEmpty()) {
                    TagsNextToCard(R.string.tags_before, tagsNextTo, currency) { appViewModel.openSpendsIn(it, spends.taggedWith(it)) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        if (spends.isNotEmpty()) {
            val exportCSVLaunch = rememberExportCSV(
                appViewModel = appViewModel,
                spendsViewModel = spendsViewModel,
                activityResultRegistryOwner = activityResultRegistryOwner,
                pastBudget = budget,
            )

            ButtonRow(
                icon = painterResource(R.drawable.ic_file_download),
                text = stringResource(R.string.export_to_csv),
                onClick = { exportCSVLaunch() },
            )
        }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.error) {
            ButtonRow(
                icon = painterResource(R.drawable.ic_delete_forever),
                text = stringResource(R.string.delete_budget),
                onClick = { isDeleting = true },
            )
        }
    }

    if (isDeleting) {
        val deleted = stringResource(R.string.budget_deleted)
        val undo = stringResource(R.string.remove_spent_undo)

        AlertDialog(
            onDismissRequest = { isDeleting = false },
            title = { Text(stringResource(R.string.delete_budget_title)) },
            text = {
                Text(pluralStringResource(R.plurals.delete_budget_description, budget.spends.size, budget.spends.size))
            },
            confirmButton = {
                TextButton(onClick = {
                    isDeleting = false
                    spendsViewModel.deletePastBudget(period.uid) { undoDelete ->
                        appViewModel.showSnackbar(deleted, undo, SnackbarDuration.Long) {
                            if (it == SnackbarResult.ActionPerformed) undoDelete()
                        }
                    }
                    onClose()
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { isDeleting = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
fun datesOf(budget: PastBudget): String {
    val startDate = budget.period.startDate
    val finishDate = budget.endDate
    val finish = prettyDate(finishDate, pattern = "d MMM yyyy", simplifyIfToday = false)

    if (isSameDay(startDate, finishDate)) return finish

    val isSameYear = startDate.toLocalDate().year == finishDate.toLocalDate().year

    val start = prettyDate(
        startDate,
        pattern = if (isSameYear) "d MMM" else "d MMM yyyy",
        simplifyIfToday = false,
    )

    return "$start – $finish"
}

@Composable
private fun PastBudgetsLayout(
    title: String,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val topPadding = LocalBottomSheetScrollState.current.topPadding
    val bottomPadding = LocalWindowInsets.current.calculateBottomPadding().coerceAtLeast(16.dp)

    Surface(Modifier.padding(top = topPadding)) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.back),
                        modifier = Modifier.size(24.dp),
                    )
                }
                Text(
                    modifier = Modifier.weight(1f),
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.width(48.dp))
            }
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = bottomPadding)
            ) {
                content()
            }
        }
    }
}
