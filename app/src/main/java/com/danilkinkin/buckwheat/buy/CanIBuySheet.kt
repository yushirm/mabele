package com.danilkinkin.buckwheat.buy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.bills.Bill
import com.danilkinkin.buckwheat.bills.BillDialog
import com.danilkinkin.buckwheat.bills.HowOften
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.DayShares
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.history.readLimit
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.isToday
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.wallet.WALLET_SHEET
import java.math.BigDecimal
import java.math.RoundingMode

const val CAN_I_BUY_SHEET = "canIBuy"

/** What most shops do. */
private const val PARTS = 3

/** Null until everything is loaded, and when there's no budget, it's over or today isn't worked out. */
@Composable
fun SpendsViewModel.moneyNow(): MoneyNow? {
    val budget by this.budget.observeAsState()
    val spent by this.spent.observeAsState()
    val dailyBudget by this.dailyBudget.observeAsState()
    val spentToday by spentFromDailyBudget.observeAsState()
    val workedOut by lastChangeDailyBudgetDate.observeAsState()
    val finish by finishPeriodDate.observeAsState()
    val endedEarly by finishPeriodActualDate.observeAsState()
    val shares by dayShares.observeAsState(DayShares())
    val isTracking by isJustTracking.observeAsState(false)
    val today = dayNow()

    if (isTracking || endedEarly != null || workedOut?.let { isToday(it) } != true) return null

    return MoneyNow(
        left = (budget ?: return null) - (spent ?: return null) - (spentToday ?: return null),
        leftToday = (dailyBudget ?: return null) - spentToday!!,
        today = today,
        finish = finish?.toLocalDate()?.takeIf { it >= today } ?: return null,
        shares = shares,
    )
}

/** Type a price, and see what it does to the days that are left. Or keep it for later. */
@Composable
fun CanIBuySheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val wishes by spendsViewModel.wishes.observeAsState(emptyList())
    val now = spendsViewModel.moneyNow()
    var priceText by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    val price = readLimit(priceText)
    val hourlyPay by appViewModel.hourlyPay.observeAsState()
    var isTypingPay by rememberSaveable { mutableStateOf(false) }
    var isPayingInParts by rememberSaveable { mutableStateOf(false) }
    val bills by spendsViewModel.bills.observeAsState(emptyList())
    val billAdded = stringResource(R.string.pay_in_parts_added)
    val removed = stringResource(R.string.wish_removed)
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
                text = stringResource(R.string.can_i_buy),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            OutlinedTextField(
                value = priceText,
                onValueChange = { if (AMOUNT.matches(it)) priceText = it },
                label = { Text(stringResource(R.string.can_i_buy_price)) },
                suffix = { currency.value?.let { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.can_i_buy_name)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            )
            if (now == null) {
                Text(
                    text = stringResource(R.string.ai_no_budget),
                    modifier = Modifier.padding(24.dp),
                )
            } else if (price != null) {
                AnswerCard(now.canIBuy(price), now, ::money)
            }
            if (price != null) TextButton(
                onClick = { isTypingPay = true },
                modifier = Modifier.padding(horizontal = 12.dp),
            ) {
                Text(hourlyPay?.let { stringResource(R.string.work_time, inWords(workTime(price, it))) }
                    ?: stringResource(R.string.work_time_ask))
            }
            if (price != null) TextButton(
                onClick = { isPayingInParts = true },
                modifier = Modifier.padding(horizontal = 12.dp),
            ) { Text(stringResource(R.string.pay_in_parts)) }
            if (price != null) Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = {
                    editorViewModel.resetEditingSpent()
                    editorViewModel.fillIn(UsualSpend(price, name.trim()))
                    appViewModel.closeSheet(CAN_I_BUY_SHEET)
                    appViewModel.closeSheet(WALLET_SHEET)
                }) { Text(stringResource(R.string.can_i_buy_log)) }
                FilledTonalButton(
                    // Without a name, nobody knows later what it was
                    enabled = name.isNotBlank(),
                    onClick = {
                        spendsViewModel.addWish(Wish(name.trim(), price, dayNow()))
                        priceText = ""
                        name = ""
                    },
                ) { Text(stringResource(R.string.can_i_buy_keep)) }
            }
            if (wishes.isNotEmpty()) Text(
                text = stringResource(R.string.wishes),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp),
            )
            wishes.forEach { wish ->
                ButtonRow(
                    text = wish.name,
                    description = listOfNotNull(
                        now?.let { shortAnswer(it.canIBuy(wish.price)) },
                        wish.daysWaiting(dayNow())?.let { stringResource(R.string.wish_still, it) },
                    ).joinToString("\n").ifEmpty { null },
                    iconInset = false,
                    endCaption = money(wish.price),
                    endContent = {
                        IconButton(onClick = {
                            spendsViewModel.removeWish(wish)
                            appViewModel.showSnackbar(removed, undo, SnackbarDuration.Long) {
                                if (it == SnackbarResult.ActionPerformed) spendsViewModel.addWish(wish)
                            }
                        }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.delete),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    onClick = {
                        name = wish.name
                        priceText = wish.price.stripTrailingZeros().toPlainString()
                    },
                )
            }
        }
    }

    if (isPayingInParts && price != null) BillDialog(
        bill = null,
        // The first part is paid in the shop
        suggestion = Bill(
            name.trim(), price.divide(PARTS.toBigDecimal(), 2, RoundingMode.CEILING), dayNow(), HowOften.MONTH, times = PARTS,
        ),
        taken = bills.filter { it.next(dayNow()) != null }.map { it.name },
        currency = currency,
        onSave = {
            isPayingInParts = false
            spendsViewModel.addBill(it)
            appViewModel.showSnackbar(billAdded)
            priceText = ""
            name = ""
        },
        onClose = { isPayingInParts = false },
    )
    if (isTypingPay) HourlyPayDialog(
        pay = hourlyPay,
        currency = currency,
        onSave = {
            isTypingPay = false
            appViewModel.setHourlyPay(it)
        },
        onClose = { isTypingPay = false },
    )
}

@Composable
fun AnswerCard(answer: CanIBuy, now: MoneyNow, money: (BigDecimal) -> String) = Card(
    modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 8.dp),
    shape = RoundedCornerShape(22.dp),
    colors = when (answer) {
        is CanIBuy.No -> CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )
        else -> CardDefaults.cardColors()
    },
) {
    val lines = when (answer) {
        is CanIBuy.Today -> listOfNotNull(
            stringResource(R.string.can_i_buy_today, money(answer.leftToday)),
            if (now.daysAfterToday > 0) stringResource(R.string.can_i_buy_no_change) else null,
        )
        is CanIBuy.Later -> listOfNotNull(
            stringResource(
                if (now.shares.isEven) R.string.can_i_buy_later else R.string.can_i_buy_later_weekday, money(answer.perDay), money(answer.perDayAfter),
            ),
            answer.fitsFrom?.let {
                stringResource(R.string.can_i_buy_wait, prettyDate(it.toDate(), pattern = "EEEE d MMMM"))
            },
        )
        is CanIBuy.No -> listOf(stringResource(R.string.can_i_buy_short, money(now.left), money(answer.short)))
    }

    Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(
                when (answer) {
                    is CanIBuy.Today -> R.string.can_i_buy_yes
                    is CanIBuy.Later -> R.string.can_i_buy_yes_but
                    is CanIBuy.No -> R.string.can_i_buy_no
                }
            ),
            style = MaterialTheme.typography.titleLarge,
        )
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
    }
}

/** 2 hours and 15 minutes. Leaves out what's zero. */
@Composable
private fun inWords(time: WorkTime): String = listOf(
    R.plurals.working_days to time.days,
    R.plurals.hours to time.hours,
    R.plurals.minutes to time.minutes,
)
    .filter { it.second > 0 }
    .map { (words, count) -> pluralStringResource(words, count, count) }
    .let { if (it.size < 2) it.joinToString() else stringResource(R.string.time_and_time, it[0], it[1]) }

@Composable
private fun HourlyPayDialog(pay: BigDecimal?, currency: ExtendCurrency, onSave: (BigDecimal?) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(pay?.stripTrailingZeros()?.toPlainString().orEmpty()) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.hourly_pay)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (AMOUNT.matches(it)) text = it },
                label = { Text(stringResource(R.string.hourly_pay_label)) },
                supportingText = { Text(stringResource(R.string.hourly_pay_hint)) },
                suffix = { currency.value?.let { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = {
            // Empty forgets it
            TextButton(
                enabled = readLimit(text) != null || (text.isEmpty() && pay != null),
                onClick = { onSave(readLimit(text)) },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun shortAnswer(answer: CanIBuy): String = when (answer) {
    is CanIBuy.Today -> stringResource(R.string.wish_today)
    is CanIBuy.Later -> answer.fitsFrom?.let {
        stringResource(R.string.wish_from, prettyDate(it.toDate(), pattern = "EEE d MMM"))
    } ?: stringResource(R.string.wish_later)
    is CanIBuy.No -> stringResource(R.string.wish_no)
}
