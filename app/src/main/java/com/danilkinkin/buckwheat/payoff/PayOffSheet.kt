package com.danilkinkin.buckwheat.payoff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.analytics.nameOf
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.history.readLimit
import com.danilkinkin.buckwheat.util.numberFormat
import java.math.BigDecimal
import java.time.YearMonth

const val PAY_OFF_SHEET = "payOff"

/** When a debt is gone, and what paying a bit more saves. Only works it out, and keeps nothing. */
@Composable
fun PayOffSheet(spendsViewModel: SpendsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    var debtText by rememberSaveable { mutableStateOf("") }
    var rateText by rememberSaveable { mutableStateOf("") }
    var payText by rememberSaveable { mutableStateOf("") }
    var extraText by rememberSaveable { mutableStateOf("") }
    val debt = readLimit(debtText)
    val pay = readLimit(payText)
    val extra = readLimit(extraText)
    // No interest is fine too
    val rate = readLimit(rateText) ?: BigDecimal.ZERO

    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()

    @Composable
    fun Field(text: String, onChange: (String) -> Unit, label: Int, suffix: String?) = OutlinedTextField(
        value = text,
        onValueChange = { if (AMOUNT.matches(it)) onChange(it) },
        label = { Text(stringResource(label)) },
        suffix = { suffix?.let { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp),
    )

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
        ) {
            Text(
                text = stringResource(R.string.pay_off),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Field(debtText, { debtText = it }, R.string.pay_off_debt, currency.value)
            Field(rateText, { rateText = it }, R.string.pay_off_rate, "%")
            Field(payText, { payText = it }, R.string.pay_off_month, currency.value)
            Field(extraText, { extraText = it }, R.string.pay_off_extra, currency.value)

            if (debt != null && pay != null) {
                val plan = payOff(debt, rate, pay)
                val faster = extra?.let { payOff(debt, rate, pay + it) }

                Answer(plan, ::money)
                if (faster != null) {
                    Answer(
                        faster,
                        ::money,
                        title = stringResource(R.string.pay_off_with_extra, money(extra)),
                        saved = plan?.let { it.interest - faster.interest },
                    )
                }
                Text(
                    text = stringResource(R.string.pay_off_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun Answer(plan: PayOff?, money: (BigDecimal) -> String, title: String? = null, saved: BigDecimal? = null) =
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (title != null) Text(title, style = MaterialTheme.typography.labelMedium)
            if (plan == null) {
                Text(stringResource(R.string.pay_off_never), style = MaterialTheme.typography.titleMedium)
                return@Column
            }
            Text(
                // The first payment is next month
                text = stringResource(R.string.pay_off_done, nameOf(YearMonth.now().plusMonths(plan.months.toLong()))),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = pluralStringResource(R.plurals.pay_off_times, plan.months, plan.months),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (plan.interest.signum() > 0) Text(
                text = stringResource(R.string.pay_off_interest, money(plan.interest)),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (saved != null && saved.signum() > 0) Text(
                text = stringResource(R.string.pay_off_saves, money(saved)),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
