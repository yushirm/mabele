package com.danilkinkin.buckwheat.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.numberFormat

/** Turns the amount being typed into money in, instead of a spend. */
@Composable
fun MoneyInSwitch(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
) {
    val isMoneyIn by editorViewModel.isMoneyIn.observeAsState(false)
    val finishPeriodDate by spendsViewModel.finishPeriodDate.observeAsState()

    // No budget yet, so there's nothing to add the money to
    if (finishPeriodDate == null) return

    EditorSwitch(
        isOn = isMoneyIn,
        label = stringResource(R.string.money_in),
        onChange = { editorViewModel.isMoneyIn.value = it },
    )
}

/** Turns the amount being edited into what came back for that spend. */
@Composable
fun RefundSwitch(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val isRefund by editorViewModel.isRefund.observeAsState(false)
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val spend = editorViewModel.editedTransaction ?: return

    if (spend.type != TransactionType.SPENT || spend.value.signum() <= 0) return

    EditorSwitch(
        isOn = isRefund,
        label = if (isRefund) {
            stringResource(R.string.refund_of, numberFormat(context, spend.value, currency).trim())
        } else {
            stringResource(R.string.refund)
        },
        onChange = { editorViewModel.setRefund(it) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorSwitch(isOn: Boolean, label: String, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        FilterChip(
            selected = isOn,
            onClick = { onChange(!isOn) },
            shape = CircleShape,
            label = { Text(label) },
            leadingIcon = {
                Icon(
                    painter = painterResource(if (isOn) R.drawable.ic_apply else R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            },
        )
    }
}
