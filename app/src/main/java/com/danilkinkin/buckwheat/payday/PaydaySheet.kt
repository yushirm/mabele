package com.danilkinkin.buckwheat.payday

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.danilkinkin.buckwheat.bills.toSetAside
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.DayShares
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.editor.dateTimeEdit.DatePickerDialog
import com.danilkinkin.buckwheat.goals.progressOf
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.history.readLimit
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.wallet.WALLET_SHEET
import java.math.BigDecimal
import java.time.LocalDate

const val PAYDAY_SHEET = "payday"

/** Divides what came in, and starts a budget with what's left for the days. Nothing changes before the button. */
@Composable
fun PaydaySheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val today = dayNow()
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val bills by spendsViewModel.bills.observeAsState(emptyList())
    val goals by spendsViewModel.goals.observeAsState(emptyList())
    val setAside by spendsViewModel.setAside.observeAsState(emptyList())
    val pastBudgets by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val repeat by spendsViewModel.repeat.observeAsState()
    val shares by spendsViewModel.dayShares.observeAsState(DayShares())
    val usualBuffer by spendsViewModel.buffer.observeAsState()
    var cameInText by rememberSaveable { mutableStateOf("") }
    // Null until it's typed in, so what's suggested can still arrive
    var bufferText by rememberSaveable { mutableStateOf<String?>(null) }
    val goalTexts = remember { mutableStateMapOf<String, String>() }
    var pickedDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var isPickingDay by remember { mutableStateOf(false) }

    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()
    fun text(amount: BigDecimal?) = amount?.takeIf { it.signum() > 0 }?.stripTrailingZeros()?.toPlainString().orEmpty()

    val lastDay = pickedDay ?: repeat?.lastDay(today) ?: today.plusMonths(1).minusDays(1)
    val billRows = bills.toSetAside(today, lastDay)
    // A goal with a bill gets its money from that
    val open = goals
        .filter { goal -> billRows.none { it.comment.equals(goal.name, ignoreCase = true) } }
        .map { progressOf(it, setAside, currency, pastBudgets, today) }
        .filter { !it.isReached }
    val forGoals = open.associate { it.goal to readLimit(goalTexts[it.goal.name] ?: text(it.perMonth)) }
    val buffer = readLimit(bufferText ?: text(usualBuffer))
    val cameIn = readLimit(cameInText)

    @Composable
    fun Field(text: String, onChange: (String) -> Unit, label: String, hint: String? = null) = OutlinedTextField(
        value = text,
        onValueChange = { if (AMOUNT.matches(it)) onChange(it) },
        label = { Text(label) },
        supportingText = hint?.let { { Text(it) } },
        suffix = { currency.value?.let { Text(it) } },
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
                text = stringResource(R.string.payday),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Text(
                text = stringResource(R.string.payday_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            Field(cameInText, { cameInText = it }, stringResource(R.string.payday_came_in))
            TextButton(onClick = { isPickingDay = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(
                    stringResource(
                        R.string.payday_until,
                        prettyDate(lastDay.toDate(), pattern = "EEE d MMM", simplifyIfToday = false),
                    )
                )
            }
            open.forEach {
                Field(
                    text = goalTexts[it.goal.name] ?: text(it.perMonth),
                    onChange = { new -> goalTexts[it.goal.name] = new },
                    label = it.goal.name,
                    hint = stringResource(R.string.goal_to_go, money(it.left)),
                )
            }
            Field(bufferText ?: text(usualBuffer), { bufferText = it }, stringResource(R.string.payday_buffer))

            if (cameIn != null) {
                val plan = PaydayPlan(
                    cameIn = cameIn,
                    bills = billRows.total(),
                    goals = forGoals.values.filterNotNull().fold(BigDecimal.ZERO) { sum, it -> sum + it },
                    buffer = buffer ?: BigDecimal.ZERO,
                )

                PlanCard(plan, plan.aDay(today, lastDay, shares), shares.isEven, ::money)
                Text(
                    text = stringResource(R.string.payday_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                Button(
                    enabled = plan.forDays.signum() > 0,
                    onClick = {
                        spendsViewModel.startPayday(
                            cameIn, lastDay, buffer,
                            forGoals.mapNotNull { (goal, amount) -> amount?.let { goal to it } },
                        ) {
                            appViewModel.closeSheet(PAYDAY_SHEET)
                            appViewModel.closeSheet(WALLET_SHEET)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                ) { Text(stringResource(R.string.payday_start)) }
            }
        }
    }

    if (isPickingDay) DatePickerDialog(
        initDate = lastDay,
        disableBeforeDate = today,
        onSelect = {
            pickedDay = it
            isPickingDay = false
        },
        onClose = { isPickingDay = false },
    )
}

@Composable
private fun PlanCard(plan: PaydayPlan, aDay: BigDecimal, isEven: Boolean, money: (BigDecimal) -> String) = Card(
    modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
    shape = RoundedCornerShape(22.dp),
) {
    Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            R.string.bills to plan.bills,
            R.string.goals to plan.goals,
            R.string.payday_buffer to plan.buffer,
        ).filter { (_, amount) -> amount.signum() > 0 }.forEach { (label, amount) ->
            Row {
                Text(stringResource(label), modifier = Modifier.weight(1f))
                Text(money(amount))
            }
        }
        if (plan.forDays.signum() > 0) {
            Text(stringResource(R.string.payday_for_days, money(plan.forDays)), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (isEven) R.string.payday_a_day else R.string.payday_a_weekday, money(aDay)))
        } else {
            Text(
                stringResource(R.string.payday_too_much, money(plan.forDays.abs())),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
