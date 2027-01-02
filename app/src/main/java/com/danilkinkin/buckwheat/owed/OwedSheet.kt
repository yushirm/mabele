package com.danilkinkin.buckwheat.owed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.buy.moneyNow
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.history.readLimit
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import java.math.BigDecimal

const val OWED_SHEET = "owed"

@Composable
fun OwedSheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val debts by spendsViewModel.debts.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val hasBudget = spendsViewModel.moneyNow() != null
    var isAdding by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Debt?>(null) }
    val undo = stringResource(R.string.remove_spent_undo)
    val deleted = stringResource(R.string.owed_deleted)
    val paid = stringResource(R.string.owed_paid)

    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()

    fun offerUndo(message: String, onUndo: () -> Unit) =
        appViewModel.showSnackbar(message, undo, SnackbarDuration.Long) {
            if (it == SnackbarResult.ActionPerformed) onUndo()
        }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
        ) {
            Text(
                text = stringResource(R.string.owed),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Text(
                text = stringResource(R.string.owed_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Button(
                onClick = { isAdding = true },
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            ) { Text(stringResource(R.string.owed_add)) }

            listOf(false, true).forEach { isMine ->
                val these = debts.filter { it.isMine == isMine }
                if (these.isEmpty()) return@forEach

                Text(
                    text = stringResource(
                        if (isMine) R.string.owed_you_owe else R.string.owed_to_you,
                        money(these.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount }),
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
                )
                these.sortedBy { it.since }.forEach {
                    val since = prettyDate(it.since.toDate(), pattern = "d MMM yyyy", simplifyIfToday = false)

                    ButtonRow(
                        text = it.person,
                        description = if (it.reason.isEmpty()) stringResource(R.string.owed_since, since)
                        else stringResource(R.string.owed_for_since, it.reason, since),
                        iconInset = false,
                        endCaption = money(it.amount),
                        onClick = { picked = it },
                    )
                }
            }
        }
    }

    if (isAdding) AddDialog(
        currency = currency,
        onSave = {
            isAdding = false
            spendsViewModel.addDebt(it)
        },
        onClose = { isAdding = false },
    )

    picked?.let { debt ->
        PayBackDialog(
            debt = debt,
            canLog = hasBudget,
            currency = currency,
            onPaid = { amount, log ->
                picked = null
                spendsViewModel.payBack(debt, amount, log) { undoPaid -> offerUndo(paid, undoPaid) }
            },
            onDelete = {
                picked = null
                spendsViewModel.removeDebt(debt)
                offerUndo(deleted) { spendsViewModel.addDebt(debt) }
            },
            onClose = { picked = null },
        )
    }
}

@Composable
private fun AddDialog(currency: ExtendCurrency, onSave: (Debt) -> Unit, onClose: () -> Unit) {
    var person by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var isMine by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.owed_add)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to R.string.owed_they_owe, true to R.string.owed_i_owe).forEach { (mine, label) ->
                        FilterChip(
                            selected = isMine == mine,
                            onClick = { isMine = mine },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = person,
                    onValueChange = { person = it },
                    label = { Text(stringResource(R.string.owed_who)) },
                    singleLine = true,
                )
                AmountField(amount, currency) { amount = it }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(stringResource(R.string.owed_what_for)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = person.isNotBlank() && readLimit(amount) != null,
                onClick = {
                    onSave(Debt(person.trim(), readLimit(amount)!!, isMine, reason.trim(), dayNow()))
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

/** All of it or a part. Logging it is on from the start, because that's money the budget gets or loses. */
@Composable
private fun PayBackDialog(
    debt: Debt,
    canLog: Boolean,
    currency: ExtendCurrency,
    onPaid: (amount: BigDecimal, log: Boolean) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    var text by remember { mutableStateOf(debt.amount.stripTrailingZeros().toPlainString()) }
    var log by remember { mutableStateOf(true) }
    val amount = readLimit(text)

    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(stringResource(if (debt.isMine) R.string.owed_pay_back else R.string.owed_paid_me_back, debt.person))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AmountField(text, currency) { text = it }
                if (canLog) Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(log, role = Role.Checkbox, onValueChange = { log = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = log, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                    Text(stringResource(if (debt.isMine) R.string.owed_log_spend else R.string.owed_log_money_in))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = amount != null && amount <= debt.amount,
                onClick = { onPaid(amount!!, log && canLog) },
            ) { Text(stringResource(R.string.owed_paid_back)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
                TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun AmountField(value: String, currency: ExtendCurrency, onChange: (String) -> Unit) = OutlinedTextField(
    value = value,
    onValueChange = { if (AMOUNT.matches(it)) onChange(it) },
    label = { Text(stringResource(R.string.bill_amount)) },
    suffix = { currency.value?.let { Text(it) } },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
)
