package com.danilkinkin.buckwheat.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.CheckedRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.DayShares
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.history.readLimit
import com.danilkinkin.buckwheat.util.numberFormat
import java.math.BigDecimal

const val DAYS_SHEET = "days"

/** How the money is divided over the days, and what's kept away from them. */
@Composable
fun DaysSheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val shares by spendsViewModel.dayShares.observeAsState(DayShares())
    val buffer by spendsViewModel.buffer.observeAsState()
    val noSpendTarget by spendsViewModel.noSpendTarget.observeAsState()
    val kept by spendsViewModel.kept.observeAsState(emptyList())
    val left = kept.total()
    val used = stringResource(R.string.buffer_used)
    val undo = stringResource(R.string.remove_spent_undo)

    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()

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
                text = stringResource(R.string.days_sheet),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Part(stringResource(R.string.weekends_get), stringResource(R.string.weekends_get_description))
            DayShares.CHOICES.forEach { choice ->
                CheckedRow(
                    checked = shares.weekend.compareTo(choice) == 0,
                    onValueChange = { spendsViewModel.setWeekendShare(choice) },
                    text = if (choice.compareTo(BigDecimal.ONE) == 0) stringResource(R.string.weekends_same)
                    else stringResource(R.string.weekends_times, choice.toPlainString()),
                )
            }

            Part(stringResource(R.string.buffer), stringResource(R.string.buffer_description))
            AmountRow(
                label = stringResource(R.string.buffer_each),
                start = buffer,
                button = stringResource(R.string.save),
                currency = currency,
                // Empty takes it off
                canSave = { it != buffer },
                onSave = { spendsViewModel.setBuffer(it) },
            )
            if (left.signum() > 0) {
                Text(
                    text = stringResource(R.string.buffer_left, money(left)),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
                )
                AmountRow(
                    label = stringResource(R.string.buffer_use),
                    start = null,
                    button = stringResource(R.string.buffer_use_button),
                    currency = currency,
                    canSave = { it != null && it <= left },
                    onSave = { amount ->
                        spendsViewModel.useBuffer(amount!!) { undoUse ->
                            appViewModel.showSnackbar(used, undo, SnackbarDuration.Long) {
                                if (it == SnackbarResult.ActionPerformed) undoUse()
                            }
                        }
                    },
                )
            }

            Part(stringResource(R.string.no_spend), stringResource(R.string.no_spend_description))
            val daysFocus = LocalFocusManager.current
            var daysText by remember(noSpendTarget) { mutableStateOf(noSpendTarget?.toString().orEmpty()) }
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = daysText,
                    onValueChange = { if (it.length < 4 && it.all { digit -> digit in '0'..'9' }) daysText = it },
                    label = { Text(stringResource(R.string.no_spend_each)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                val days = daysText.toIntOrNull()?.takeIf { it > 0 }
                Button(
                    enabled = days != noSpendTarget,
                    onClick = {
                        spendsViewModel.setNoSpendTarget(days)
                        daysFocus.clearFocus()
                    },
                ) { Text(stringResource(R.string.save)) }
            }
        }
    }
}

@Composable
private fun Part(title: String, description: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
    )
    Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
    )
}

@Composable
private fun AmountRow(
    label: String,
    start: BigDecimal?,
    button: String,
    currency: ExtendCurrency,
    canSave: (BigDecimal?) -> Boolean,
    onSave: (BigDecimal?) -> Unit,
) {
    val focus = LocalFocusManager.current
    var text by remember(start) { mutableStateOf(start?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    val amount = readLimit(text)

    Row(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { if (AMOUNT.matches(it)) text = it },
            label = { Text(label) },
            suffix = { currency.value?.let { Text(it) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
        )
        Button(enabled = canSave(amount), onClick = {
            onSave(amount)
            // The keyboard covers what it did
            focus.clearFocus()
            if (start == null) text = ""
        }) { Text(button) }
    }
}
