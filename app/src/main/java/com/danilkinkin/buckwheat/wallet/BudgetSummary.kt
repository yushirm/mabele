package com.danilkinkin.buckwheat.wallet

import androidx.compose.foundation.layout.*
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.analytics.TrackingCard
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.bills.wentOff
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.analytics.RestAndSpentBudgetCard
import com.danilkinkin.buckwheat.analytics.WholeBudgetCard
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.toLocalDate

@Composable
fun BudgetSummary(
    appViewModel: AppViewModel = hiltViewModel(),
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    onEdit: () -> Unit = {},
) {
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val topUps by spendsViewModel.topUps.observeAsState(emptyList())
    val wholeBudget = spendsViewModel.budget.value!!
    val isTracking by spendsViewModel.isJustTracking.observeAsState(false)

    if (isTracking) {
        val today = dayNow()
        val spends by spendsViewModel.spends.observeAsState(emptyList())
        val setAside by spendsViewModel.setAside.observeAsState(emptyList())

        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            TrackingCard(
                spent = spends.total() + setAside.wentOff(today).total(),
                cameIn = topUps.total(),
                start = spendsViewModel.startPeriodDate.value!!.toLocalDate(),
                until = today,
                currency = currency,
            )
            FilledTonalButton(onClick = onEdit, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(stringResource(R.string.tracking_set_budget))
            }
        }
        return
    }

    Column(Modifier.padding(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 16.dp)) {
        RestAndSpentBudgetCard(
            modifier = Modifier,
            bigVariant = true,
            appViewModel = appViewModel,
            spendsViewModel = spendsViewModel,
        )
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            WholeBudgetCard(
                modifier = Modifier.weight(1f),
                bigVariant = false,
                budget = wholeBudget,
                currency = currency,
                startDate = spendsViewModel.startPeriodDate.value!!,
                finishDate = spendsViewModel.finishPeriodDate.value!!,
                topUps = topUps,
            )
            Spacer(modifier = Modifier.width(16.dp))
            DaysLeftCard(
                startDate = spendsViewModel.startPeriodDate.value!!,
                finishDate = spendsViewModel.finishPeriodDate.value!!,
            )
        }
        EditButton(onClick = { onEdit() })
    }
}
