package com.danilkinkin.buckwheat.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.calories.CaloriesViewModel
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.details.DetailsButton
import com.danilkinkin.buckwheat.editor.dateTimeEdit.DatePickerDialog
import com.danilkinkin.buckwheat.editor.workOut.EntryHelper
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import java.time.LocalDate

/** For a new entry: which day it was, and whether it's money in or something eaten instead of a spend. */
@Composable
fun NewEntrySwitches(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
    caloriesViewModel: CaloriesViewModel = hiltViewModel(),
) {
    val isMoneyIn by editorViewModel.isMoneyIn.observeAsState(false)
    val isCalories by editorViewModel.isCalories.observeAsState(false)
    val calorieTarget by caloriesViewModel.target.observeAsState()
    val spendDay by editorViewModel.spendDay.observeAsState()
    val startPeriodDate by spendsViewModel.startPeriodDate.observeAsState()
    val finishPeriodDate by spendsViewModel.finishPeriodDate.observeAsState()
    var isPickingDay by remember { mutableStateOf(false) }

    // No budget yet, so there's nothing to add to
    if (finishPeriodDate == null && calorieTarget == null) return

    val firstDay = startPeriodDate?.toLocalDate() ?: LocalDate.now()

    SwitchesRow {
        if (!isMoneyIn && !isCalories && finishPeriodDate != null && EntryHelper(spendsViewModel, editorViewModel)) {
            Spacer(Modifier.width(8.dp))
        }
        // On the first day there's no other day to pick
        if (!isMoneyIn && !isCalories && firstDay.isBefore(LocalDate.now())) {
            EditorSwitch(
                isOn = spendDay != null,
                label = when (val day = spendDay) {
                    null -> stringResource(R.string.today)
                    LocalDate.now().minusDays(1) -> stringResource(R.string.yesterday)
                    else -> prettyDate(day.toDate(), pattern = "d MMM", simplifyIfToday = false)
                },
                icon = R.drawable.ic_calendar,
                onChange = { isPickingDay = true },
            )
            Spacer(Modifier.width(8.dp))
        }
        if (!isCalories && finishPeriodDate != null) EditorSwitch(
            isOn = isMoneyIn,
            label = stringResource(R.string.money_in),
            onChange = {
                editorViewModel.spendDay.value = null
                editorViewModel.isMoneyIn.value = it
            },
        )
        if (!isMoneyIn && calorieTarget != null) {
            Spacer(Modifier.width(8.dp))
            EditorSwitch(
                isOn = isCalories,
                label = stringResource(R.string.calories),
                onChange = {
                    editorViewModel.spendDay.value = null
                    editorViewModel.isCalories.value = it
                },
            )
        }
    }

    if (isPickingDay) {
        DatePickerDialog(
            initDate = spendDay ?: LocalDate.now(),
            disableBeforeDate = firstDay,
            disableAfterDate = LocalDate.now(),
            onSelect = {
                editorViewModel.spendDay.value = it.takeIf { day -> day != LocalDate.now() }
                isPickingDay = false
            },
            onClose = { isPickingDay = false },
        )
    }
}

/** Turns the amount being edited into what came back for that spend. */
@Composable
fun RefundSwitch(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val isRefund by editorViewModel.isRefund.observeAsState(false)
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val spend = editorViewModel.editedTransaction ?: return

    if (spend.type != TransactionType.SPENT || spend.value.signum() <= 0) return

    SwitchesRow {
        if (!isRefund) {
            DetailsButton(spendsViewModel, editorViewModel, appViewModel)
            Spacer(Modifier.width(8.dp))
        }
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
}

@Composable
private fun SwitchesRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // All of them don't fit on a small screen
            .horizontalScroll(rememberScrollState(), reverseScrolling = true)
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.End,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorSwitch(
    isOn: Boolean,
    label: String,
    icon: Int = if (isOn) R.drawable.ic_apply else R.drawable.ic_add,
    onChange: (Boolean) -> Unit,
) {
    FilterChip(
        selected = isOn,
        onClick = { onChange(!isOn) },
        shape = CircleShape,
        label = { Text(label) },
        leadingIcon = {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
        },
    )
}
