package com.danilkinkin.buckwheat.bank

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.CheckedRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.bills.stillToGoOff
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.goals.progressOf
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.wallet.WALLET_SHEET
import java.math.BigDecimal

const val BANK_SHEET = "bank"

@Composable
fun BankSheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val today = dayNow()
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val budget by spendsViewModel.budget.observeAsState(BigDecimal.ZERO)
    val spent by spendsViewModel.spent.observeAsState(BigDecimal.ZERO)
    val spentToday by spendsViewModel.spentFromDailyBudget.observeAsState(BigDecimal.ZERO)
    val setAside by spendsViewModel.setAside.observeAsState(emptyList())
    val kept by spendsViewModel.kept.observeAsState(emptyList())
    val goals by spendsViewModel.goals.observeAsState(emptyList())
    val closed by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val parked by spendsViewModel.parkedBudgets.observeAsState(emptyList())
    val pastBudgets = closed + parked
    val account by spendsViewModel.bankAccount.observeAsState(BankAccount())
    var text by rememberSaveable { mutableStateOf("") }

    val isBillsOnTheDay by appViewModel.isBillsOnTheDay.observeAsState(false)
    // In one line or the other, and never in both
    val inWhatIsLeft = if (isBillsOnTheDay) setAside.stillToGoOff(today) else BigDecimal.ZERO

    val check = BankCheck(
        left = budget - spent - spentToday + inWhatIsLeft,
        billsToCome = billsToCome(setAside, today) - inWhatIsLeft,
        keptBack = kept.total(),
        goals = if (!account.withGoals) BigDecimal.ZERO else goals.fold(BigDecimal.ZERO) { sum, it ->
            sum + progressOf(it, setAside, currency, pastBudgets, today).saved
        },
        notCounted = account.notCounted,
    )
    val atTheBank = text.replace(',', '.').toBigDecimalOrNull()

    fun money(amount: BigDecimal) =
        (if (amount.signum() < 0) "\u2212 " else "") + numberFormat(context, amount.abs(), currency).trim()

    /** On the keypad and not saved yet, so a tag can be picked. */
    fun log(difference: BigDecimal) {
        editorViewModel.resetEditingSpent()
        editorViewModel.isMoneyIn.value = difference.signum() > 0
        editorViewModel.fillIn(UsualSpend(difference.abs(), ""))
        appViewModel.closeSheet(BANK_SHEET)
        appViewModel.closeSheet(WALLET_SHEET)
    }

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
                text = stringResource(R.string.bank),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Text(
                text = stringResource(R.string.bank_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            OutlinedTextField(
                value = text,
                onValueChange = { if (AMOUNT.matches(it)) text = it },
                label = { Text(stringResource(R.string.bank_balance)) },
                suffix = { currency.value?.let { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            )

            if (atTheBank != null) {
                val difference = check.difference(atTheBank)

                Text(
                    text = when {
                        check.matches(atTheBank) -> stringResource(R.string.bank_matches)
                        difference.signum() < 0 -> stringResource(R.string.bank_less, money(difference.abs()))
                        else -> stringResource(R.string.bank_more, money(difference))
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                if (!check.matches(atTheBank)) {
                    Text(
                        text = stringResource(
                            if (difference.signum() < 0) R.string.bank_less_why else R.string.bank_more_why
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    )
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = { log(difference) }) {
                            Text(
                                stringResource(
                                    if (difference.signum() < 0) R.string.bank_log_spend else R.string.bank_log_money_in
                                )
                            )
                        }
                        OutlinedButton(onClick = {
                            spendsViewModel.setBankAccount(
                                account.copy(notCounted = account.notCounted + difference)
                            )
                        }) { Text(stringResource(R.string.bank_dont_count)) }
                    }
                }
            }

            Text(
                text = stringResource(R.string.bank_expected, money(check.expected)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
            )
            Line(stringResource(R.string.bank_left), money(check.left))
            if (check.billsToCome.signum() != 0) Line(stringResource(R.string.bank_bills), money(check.billsToCome))
            if (check.keptBack.signum() != 0) Line(stringResource(R.string.bank_kept), money(check.keptBack))
            if (check.goals.signum() != 0) Line(stringResource(R.string.goals), money(check.goals))
            if (check.notCounted.signum() != 0) {
                Line(stringResource(R.string.bank_not_counted), money(check.notCounted))
                OutlinedButton(
                    onClick = { spendsViewModel.setBankAccount(account.copy(notCounted = BigDecimal.ZERO)) },
                    modifier = Modifier.padding(horizontal = 24.dp),
                ) { Text(stringResource(R.string.bank_count_again)) }
            }
            if (goals.isNotEmpty()) CheckedRow(
                checked = account.withGoals,
                onValueChange = { spendsViewModel.setBankAccount(account.copy(withGoals = it)) },
                text = stringResource(R.string.bank_with_goals),
            )
        }
    }
}

@Composable
private fun Line(text: String, amount: String) = Row(
    Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 4.dp)
) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    Text(amount, style = MaterialTheme.typography.bodyLarge)
}
