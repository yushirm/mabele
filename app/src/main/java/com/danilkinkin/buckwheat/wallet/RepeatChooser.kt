package com.danilkinkin.buckwheat.wallet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.CheckedRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.Repeat
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal

const val REPEAT_SHEET = "repeat"

@Composable
fun repeatLabel(repeat: Repeat?): String = when (repeat) {
    null -> stringResource(R.string.repeat_never)
    is Repeat.Monthly -> stringResource(R.string.repeat_monthly)
    is Repeat.Days -> pluralStringResource(R.plurals.repeat_days, repeat.count, repeat.count)
}

@Composable
fun RepeatChooser(spendsViewModel: SpendsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val repeat by spendsViewModel.repeat.observeAsState()
    val isWithRest by spendsViewModel.isRepeatWithRest.observeAsState(false)
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val startDate by spendsViewModel.startPeriodDate.observeAsState()
    val finishDate by spendsViewModel.finishPeriodDate.observeAsState()
    val budget by spendsViewModel.budget.observeAsState()
    val amount by produceState<BigDecimal?>(null, budget) { value = spendsViewModel.amountToRepeat() }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding().coerceAtLeast(16.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.repeat),
                    style = MaterialTheme.typography.titleLarge,
                )
            }

            val start = startDate?.toLocalDate()
            val finish = finishDate?.toLocalDate()
            if (start == null || finish == null) return@Column

            listOf(
                null,
                Repeat.monthlyAfter(finish),
                Repeat.asLongAs(start, finish),
            ).forEach { option ->
                val isChosen = repeat?.javaClass == option?.javaClass

                CheckedRow(
                    checked = isChosen,
                    // Choosing the same again keeps its day of the month
                    onValueChange = { if (!isChosen) spendsViewModel.setRepeat(option) },
                    text = repeatLabel(if (isChosen) repeat else option),
                )
            }

            if (repeat != null) {
                ButtonRow(
                    text = stringResource(R.string.repeat_with_rest),
                    description = stringResource(R.string.repeat_with_rest_description),
                    endContent = {
                        Switch(
                            modifier = Modifier.scale(0.75f),
                            checked = isWithRest,
                            onCheckedChange = { spendsViewModel.setRepeatWithRest(it) },
                        )
                    },
                    onClick = { spendsViewModel.setRepeatWithRest(!isWithRest) },
                )
                amount?.let {
                    Text(
                        text = stringResource(
                            R.string.repeat_next,
                            numberFormat(context, it, currency).trim(),
                            prettyDate(finish.plusDays(1).toDate(), pattern = "d MMMM", simplifyIfToday = false),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
                    )
                }
            }
        }
    }
}
