package com.danilkinkin.buckwheat.budgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.base.TYPING_DIALOG
import com.danilkinkin.buckwheat.bills.leftToShow
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.editor.dateTimeEdit.DatePickerDialog
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.history.readLimit
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.wallet.WALLET_SHEET
import java.math.BigDecimal
import java.util.Date

const val BUDGETS_SHEET = "budgets"

/** The first one has no name until someone gives it one. */
@Composable
fun nameOf(budget: String): String = budget.ifEmpty { stringResource(R.string.budgets_first) }

/** More than one budget at a time. Only one is used, and the others wait just as they are. */
@Composable
fun BudgetsSheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val name by spendsViewModel.budgetName.observeAsState("")
    val parked by spendsViewModel.parked.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val budget by spendsViewModel.budget.observeAsState(BigDecimal.ZERO)
    val spent by spendsViewModel.spent.observeAsState(BigDecimal.ZERO)
    val spentToday by spendsViewModel.spentFromDailyBudget.observeAsState(BigDecimal.ZERO)
    val finish by spendsViewModel.finishPeriodDate.observeAsState()
    val isTracking by spendsViewModel.isJustTracking.observeAsState(false)
    val setAside by spendsViewModel.setAside.observeAsState(emptyList())
    val waiting by spendsViewModel.parkedBudgets.observeAsState(emptyList())
    val isBillsOnTheDay by appViewModel.isBillsOnTheDay.observeAsState(false)
    var isAdding by remember { mutableStateOf(false) }
    var isNaming by remember { mutableStateOf(false) }

    fun close() {
        appViewModel.closeSheet(BUDGETS_SHEET)
        appViewModel.closeSheet(WALLET_SHEET)
    }

    @Composable
    fun about(left: BigDecimal, currency: ExtendCurrency, finish: Date?, isTracking: Boolean) =
        if (isTracking || finish == null) null else stringResource(
            R.string.budgets_left_until,
            numberFormat(context, left, currency).trim(),
            prettyDate(finish, pattern = "d MMM", simplifyIfToday = false),
        )

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
        ) {
            Text(
                text = stringResource(R.string.budgets),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Text(
                text = stringResource(R.string.budgets_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Button(
                onClick = { isAdding = true },
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            ) { Text(stringResource(R.string.budgets_add)) }

            ButtonRow(
                icon = painterResource(R.drawable.ic_apply),
                text = nameOf(name),
                description = about(
                    leftToShow(budget - spent - spentToday, setAside, dayNow(), isBillsOnTheDay), currency, finish, isTracking,
                ),
                endContent = {
                    IconButton(onClick = { isNaming = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit),
                            contentDescription = stringResource(R.string.budgets_rename),
                        )
                    }
                },
                onClick = { close() },
            )
            parked.forEach {
                ButtonRow(
                    text = nameOf(it.name),
                    description = about(
                        leftToShow(
                            it.left, waiting.find { other -> other.period.uid == it.rowsId }?.bills.orEmpty(), dayNow(), isBillsOnTheDay,
                        ),
                        ExtendCurrency.getInstance(it.currency), it.finish, it.isJustTracking,
                    ),
                    onClick = { spendsViewModel.goToBudget(it.id) { close() } },
                )
            }
        }
    }

    if (isAdding) AddBudgetDialog(
        taken = parked.map { nameOf(it.name) } + nameOf(name),
        currency = currency,
        onSave = { newName, amount, lastDay ->
            isAdding = false
            spendsViewModel.addBudget(newName, amount, lastDay) { close() }
        },
        onClose = { isAdding = false },
    )

    if (isNaming) {
        var text by remember { mutableStateOf(name) }

        AlertDialog(
            onDismissRequest = { isNaming = false },
            title = { Text(stringResource(R.string.budgets_rename)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.budgets_name)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    isNaming = false
                    spendsViewModel.setBudgetName(text)
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { isNaming = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun AddBudgetDialog(
    /** Two with the same name couldn't be told apart. */
    taken: List<String>,
    currency: ExtendCurrency,
    onSave: (name: String, amount: BigDecimal, lastDay: Date) -> Unit,
    onClose: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var lastDay by remember { mutableStateOf(dayNow().plusDays(6)) }
    var isPickingDay by remember { mutableStateOf(false) }
    val amount = readLimit(amountText)
    val isTaken = taken.any { it.equals(name.trim(), ignoreCase = true) }

    AlertDialog(
        modifier = Modifier.imePadding(),
        properties = TYPING_DIALOG,
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.budgets_add)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.budgets_name)) },
                    isError = isTaken,
                    singleLine = true,
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { if (AMOUNT.matches(it)) amountText = it },
                    label = { Text(stringResource(R.string.budgets_amount)) },
                    suffix = { currency.value?.let { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                TextButton(onClick = { isPickingDay = true }) {
                    Text(
                        stringResource(
                            R.string.budgets_last_day,
                            prettyDate(lastDay.toDate(), pattern = "EEE d MMM", simplifyIfToday = false),
                        )
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && !isTaken && amount != null,
                onClick = { onSave(name.trim(), amount!!, lastDay.toDate()) },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )

    if (isPickingDay) DatePickerDialog(
        initDate = lastDay,
        disableBeforeDate = dayNow(),
        onSelect = {
            lastDay = it
            isPickingDay = false
        },
        onClose = { isPickingDay = false },
    )
}
