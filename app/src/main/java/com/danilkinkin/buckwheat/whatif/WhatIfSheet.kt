package com.danilkinkin.buckwheat.whatif

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.buy.moneyNow
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt

const val WHAT_IF_SHEET = "whatIf"

/** Three times what there is for a day. More is over in no time, and that's clear by then. */
private val FURTHEST = BigDecimal(3)

/** Drag what a day costs, and see where the budget ends. Only looks, and changes nothing. */
@Composable
fun WhatIfSheet(spendsViewModel: SpendsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val now = spendsViewModel.moneyNow()
    // Null until it's dragged, so it starts where the budget ends at nothing
    var dragged by rememberSaveable { mutableStateOf<Float?>(null) }

    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 24.dp, bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.what_if),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            if (now == null || now.daysAfterToday < 1 || now.left.signum() <= 0) {
                Text(stringResource(if (now == null) R.string.ai_no_budget else R.string.what_if_over))
                return@Column
            }

            val fits = now.left
                .divide(now.shares.between(now.today.plusDays(1), now.finish), 0, RoundingMode.DOWN)
                .max(BigDecimal.ONE)
            val perDay = dragged?.roundToInt()?.toBigDecimal() ?: fits
            val answer = whatIf(now, perDay)
            val about = stringResource(
                if (now.shares.isEven) R.string.payday_a_day else R.string.payday_a_weekday, money(perDay),
            )
            val label = stringResource(R.string.what_if_description)

            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = money(perDay),
                style = MaterialTheme.typography.displayMedium,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Slider(
                value = perDay.toFloat(),
                onValueChange = { dragged = it },
                valueRange = 0f..(fits * FURTHEST).toFloat(),
                modifier = Modifier.semantics {
                    contentDescription = label
                    stateDescription = about
                },
            )
            if (!now.shares.isEven) Text(
                text = stringResource(R.string.what_if_weekend, money(perDay * now.shares.weekend)),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = if (answer.runsOut == null) CardDefaults.cardColors() else CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            ) {
                Text(
                    text = if (answer.runsOut == null) stringResource(
                        R.string.what_if_left, money(answer.leftAtTheEnd),
                        prettyDate(now.finish.toDate(), pattern = "EEEE d MMMM", simplifyIfToday = false),
                    ) else stringResource(
                        R.string.what_if_runs_out,
                        prettyDate(answer.runsOut.toDate(), pattern = "EEEE d MMMM", simplifyIfToday = false),
                        money(answer.leftAtTheEnd.abs()),
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }
    }
}
