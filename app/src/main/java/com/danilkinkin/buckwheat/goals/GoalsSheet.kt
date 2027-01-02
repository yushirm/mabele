package com.danilkinkin.buckwheat.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.bills.Bill
import com.danilkinkin.buckwheat.bills.BillDialog
import com.danilkinkin.buckwheat.bills.HowOften
import com.danilkinkin.buckwheat.buy.moneyNow
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.editor.dateTimeEdit.DatePickerDialog
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.history.readLimit
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import java.math.BigDecimal
import java.time.LocalDate

const val GOALS_SHEET = "goals"

private const val WHOLE_DATE = "d MMM yyyy"

private sealed interface Open {
    data object NewGoal : Open
    data class Change(val goal: Goal) : Open
    data class PutIn(val goal: Goal) : Open
    data class EveryMonth(val goal: Goal, val amount: BigDecimal?) : Open
}

@Composable
fun GoalsSheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val goals by spendsViewModel.goals.observeAsState(emptyList())
    val setAside by spendsViewModel.setAside.observeAsState(emptyList())
    val closed by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val parked by spendsViewModel.parkedBudgets.observeAsState(emptyList())
    val pastBudgets = closed + parked
    val bills by spendsViewModel.bills.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val now = spendsViewModel.moneyNow()
    var open by remember { mutableStateOf<Open?>(null) }
    val undo = stringResource(R.string.remove_spent_undo)
    val deleted = stringResource(R.string.goal_deleted)
    val putIn = stringResource(R.string.goal_put_in_done)

    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()

    fun offerUndo(message: String, onUndo: () -> Unit) =
        appViewModel.showSnackbar(message, undo, SnackbarDuration.Long) {
            if (it == SnackbarResult.ActionPerformed) onUndo()
        }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp),
        ) {
            Text(
                text = stringResource(R.string.goals),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Text(
                text = stringResource(R.string.goals_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Button(
                onClick = { open = Open.NewGoal },
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            ) { Text(stringResource(R.string.goal_add)) }

            goals.forEach { goal ->
                val progress = progressOf(goal, setAside, currency, pastBudgets, today)
                val isMonthly = bills.any {
                    it.name.equals(goal.name, ignoreCase = true) && it.next(today) != null
                }

                GoalCard(
                    progress = progress,
                    isMonthly = isMonthly,
                    money = ::money,
                    onChange = { open = Open.Change(goal) },
                    onPutIn = { open = Open.PutIn(goal) },
                    onEveryMonth = { open = Open.EveryMonth(goal, progress.perMonth) },
                )
            }
        }
    }

    when (val it = open) {
        null -> {}
        Open.NewGoal -> GoalDialog(
            goal = null,
            taken = goals.map { it.name },
            currency = currency,
            onSave = { goal ->
                open = null
                spendsViewModel.addGoal(goal)
            },
            onClose = { open = null },
        )
        is Open.Change -> GoalDialog(
            goal = it.goal,
            taken = emptyList(),
            currency = currency,
            onSave = { goal ->
                open = null
                spendsViewModel.replaceGoal(it.goal, goal)
            },
            onDelete = {
                open = null
                spendsViewModel.removeGoal(it.goal)
                offerUndo(deleted) { spendsViewModel.addGoal(it.goal) }
            },
            onClose = { open = null },
        )
        is Open.PutIn -> PutInDialog(
            goal = it.goal,
            left = now?.left,
            currency = currency,
            onSave = { amount ->
                open = null
                spendsViewModel.putInGoal(it.goal, amount) { undoPutIn -> offerUndo(putIn, undoPutIn) }
            },
            onClose = { open = null },
        )
        is Open.EveryMonth -> BillDialog(
            bill = null,
            suggestion = it.amount?.let { amount ->
                Bill(it.goal.name, amount, today.plusDays(1), HowOften.MONTH)
            } ?: Bill(it.goal.name, BigDecimal.ZERO, today.plusDays(1), HowOften.MONTH),
            taken = bills.filter { bill -> bill.next(today) != null }.map { bill -> bill.name },
            currency = currency,
            onSave = { bill ->
                open = null
                spendsViewModel.addBill(bill)
            },
            onClose = { open = null },
        )
    }
}

@Composable
private fun GoalCard(
    progress: GoalProgress,
    isMonthly: Boolean,
    money: (BigDecimal) -> String,
    onChange: () -> Unit,
    onPutIn: () -> Unit,
    onEveryMonth: () -> Unit,
) = Card(
    onClick = onChange,
    modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
    shape = RoundedCornerShape(22.dp),
) {
    Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val goal = progress.goal

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(goal.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.spent_of, money(progress.saved), money(goal.target)))
        }
        LinearProgressIndicator(
            progress = { progress.share },
            trackColor = MaterialTheme.colorScheme.surface,
            gapSize = 0.dp,
            drawStopIndicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
        )
        Text(
            when {
                progress.isReached -> stringResource(R.string.goal_reached)
                progress.perMonth != null -> stringResource(
                    R.string.goal_per_month,
                    money(progress.perMonth),
                    prettyDate(goal.by!!.toDate(), pattern = WHOLE_DATE, simplifyIfToday = false),
                )
                goal.by != null -> stringResource(R.string.goal_late, money(progress.left))
                else -> stringResource(R.string.goal_to_go, money(progress.left))
            }
        )
        if (!progress.isReached) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPutIn) { Text(stringResource(R.string.goal_put_in)) }
            if (!isMonthly) FilledTonalButton(onClick = onEveryMonth) { Text(stringResource(R.string.goal_every_month)) }
        }
    }
}

@Composable
private fun GoalDialog(
    goal: Goal?,
    taken: List<String>,
    currency: ExtendCurrency,
    onSave: (Goal) -> Unit,
    onDelete: () -> Unit = {},
    onClose: () -> Unit,
) {
    fun text(amount: BigDecimal?) =
        amount?.takeIf { it.signum() > 0 }?.stripTrailingZeros()?.toPlainString().orEmpty()

    var name by remember { mutableStateOf(goal?.name.orEmpty()) }
    var target by remember { mutableStateOf(text(goal?.target)) }
    var already by remember { mutableStateOf(text(goal?.already)) }
    var by by remember { mutableStateOf(goal?.by) }
    var isPickingDay by remember { mutableStateOf(false) }
    val isTaken = taken.any { it.equals(name.trim(), ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(if (goal == null) R.string.goal_add else R.string.goal_change)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    // The money is found by this name
                    enabled = goal == null,
                    label = { Text(stringResource(R.string.goal_name)) },
                    isError = isTaken,
                    supportingText = if (isTaken) ({ Text(stringResource(R.string.goal_name_taken)) }) else null,
                    singleLine = true,
                )
                AmountField(target, R.string.goal_target, currency) { target = it }
                AmountField(already, R.string.goal_already, currency) { already = it }
                Row {
                    TextButton(onClick = { isPickingDay = true }) {
                        Text(by?.let {
                            stringResource(
                                R.string.goal_by,
                                prettyDate(it.toDate(), pattern = WHOLE_DATE, simplifyIfToday = false),
                            )
                        } ?: stringResource(R.string.goal_by_when))
                    }
                    if (by != null) TextButton(onClick = { by = null }) { Text(stringResource(R.string.goal_any_time)) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && !isTaken && readLimit(target) != null,
                onClick = {
                    onSave(Goal(name.trim(), readLimit(target)!!, readLimit(already) ?: BigDecimal.ZERO, by))
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (goal != null) TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
                TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
            }
        },
    )

    if (isPickingDay) DatePickerDialog(
        initDate = by ?: LocalDate.now().plusMonths(6),
        disableBeforeDate = LocalDate.now(),
        onSelect = {
            by = it
            isPickingDay = false
        },
        onClose = { isPickingDay = false },
    )
}

@Composable
private fun AmountField(value: String, label: Int, currency: ExtendCurrency, onChange: (String) -> Unit) =
    OutlinedTextField(
        value = value,
        onValueChange = { if (AMOUNT.matches(it)) onChange(it) },
        label = { Text(stringResource(label)) },
        suffix = { currency.value?.let { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )

@Composable
private fun PutInDialog(
    goal: Goal,
    /** Null without a budget, and then there's nothing to take it from. */
    left: BigDecimal?,
    currency: ExtendCurrency,
    onSave: (BigDecimal) -> Unit,
    onClose: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val amount = readLimit(text)

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(goal.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AmountField(text, R.string.bill_amount, currency) { text = it }
                Text(
                    stringResource(
                        when {
                            left == null -> R.string.ai_no_budget
                            amount != null && amount > left -> R.string.goal_not_enough
                            else -> R.string.goal_put_in_hint
                        }
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = amount != null && left != null && amount <= left,
                onClick = { onSave(amount!!) },
            ) { Text(stringResource(R.string.goal_put_in)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
