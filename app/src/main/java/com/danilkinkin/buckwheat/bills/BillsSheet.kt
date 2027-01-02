package com.danilkinkin.buckwheat.bills

import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.base.TYPING_DIALOG
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.editor.dateTimeEdit.DatePickerDialog
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.history.readLimit
import com.danilkinkin.buckwheat.reminder.BillReminderRow
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal
import java.time.LocalDate

const val BILLS_SHEET = "bills"

private const val DAY_AND_MONTH = "EEE d MMM"

private val TIMES = Regex("""\d{0,3}""")

@Composable
fun BillsSheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
    activityResultRegistryOwner: ActivityResultRegistryOwner? = null,
) {
    val context = LocalContext.current
    val today = dayNow()
    val bills by spendsViewModel.bills.observeAsState(emptyList())
    val setAside by spendsViewModel.setAside.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    // One that went off once and is over has nothing left to change
    val active = bills.mapNotNull { bill -> bill.next(today)?.let { bill to it } }.sortedBy { it.second }
    var isAdding by remember { mutableStateOf(false) }
    val spends by spendsViewModel.spends.observeAsState(emptyList())
    val closed by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val found = remember(spends, closed, bills, currency, today) {
        findSubscriptions(closed.filter { it.currency == currency }.flatMap { it.spends } + spends, bills, today)
    }
    // One that was found, and is on its way to becoming a bill
    var adding by remember { mutableStateOf<Bill?>(null) }
    var editing by remember { mutableStateOf<Bill?>(null) }
    val undo = stringResource(R.string.remove_spent_undo)
    val givenBack = stringResource(R.string.bill_given_back)
    val deleted = stringResource(R.string.bill_deleted)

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
                text = stringResource(R.string.bills),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Text(
                text = stringResource(R.string.bills_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Button(
                onClick = { isAdding = true },
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            ) { Text(stringResource(R.string.bill_add)) }
            if (active.isNotEmpty()) {
                BillReminderRow(activityResultRegistryOwner, appViewModel = appViewModel)
                OnTheDayRow(appViewModel)
            }

            if (found.isNotEmpty()) {
                Heading(stringResource(R.string.bills_found))
                Text(
                    text = stringResource(R.string.bills_found_description),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
            found.forEach {
                ButtonRow(
                    text = it.name,
                    description = stringResource(R.string.bills_found_add),
                    iconInset = false,
                    endCaption = money(it.amount),
                    onClick = { adding = it },
                )
            }

            if (setAside.isNotEmpty()) {
                Heading(stringResource(R.string.bills_in_this_budget))
                Text(
                    text = billsSummary(setAside, today, ::money),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
            setAside.forEach { row ->
                val day = row.date.toLocalDate()

                ButtonRow(
                    text = row.comment,
                    description = stringResource(
                        when {
                            // Only bills start with the day. See SpendsRepository.putInGoal.
                            row.date != day.toDate() -> R.string.bill_is_goal
                            day < today -> R.string.bill_went_off
                            else -> R.string.bill_goes_off
                        },
                        prettyDate(row.date, pattern = DAY_AND_MONTH),
                    ),
                    iconInset = false,
                    endCaption = money(row.value),
                    endContent = {
                        IconButton(onClick = {
                            spendsViewModel.skipBill(row)
                            offerUndo(givenBack) { spendsViewModel.undoSkipBill(row) }
                        }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.bill_not_this_time),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    onClick = { editing = bills.find { it.name == row.comment } },
                )
            }

            if (active.isNotEmpty()) Heading(stringResource(R.string.bills_all))
            val perMonth = active.map { it.first }.perMonth()
            if (active.size > 1 && perMonth.signum() > 0) Text(
                text = stringResource(R.string.bills_per_month, money(perMonth), money(perMonth * BigDecimal(12))),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            active.forEach { (bill, next) ->
                ButtonRow(
                    text = bill.name,
                    description = stringResource(
                        R.string.bill_next, howOften(bill.howOften), prettyDate(next.toDate(), pattern = DAY_AND_MONTH),
                    ) + (bill.timesLeft(today)?.let { "\n" + pluralStringResource(R.plurals.bill_times_left, it, it) } ?: "") +
                            (bill.was?.let { "\n" + was(bill, it, ::money) } ?: ""),
                    iconInset = false,
                    endCaption = money(bill.amount),
                    onClick = { editing = bill },
                )
            }
        }
    }

    if (isAdding) BillDialog(
        bill = null,
        taken = active.map { it.first.name },
        currency = currency,
        onSave = {
            isAdding = false
            spendsViewModel.addBill(it)
        },
        onClose = { isAdding = false },
    )

    adding?.let { suggestion ->
        BillDialog(
            bill = null,
            suggestion = suggestion,
            taken = active.map { it.first.name },
            currency = currency,
            onSave = {
                adding = null
                spendsViewModel.addBill(it)
            },
            onClose = { adding = null },
        )
    }

    editing?.let { bill ->
        BillDialog(
            bill = bill,
            taken = active.map { it.first.name } - bill.name,
            currency = currency,
            onSave = {
                editing = null
                spendsViewModel.replaceBill(bill, it)
            },
            onDelete = {
                editing = null
                spendsViewModel.removeBill(bill) { undoRemove -> offerUndo(deleted, undoRemove) }
            },
            onClose = { editing = null },
        )
    }
}

/** Not everyone's bank and budget have to look the same, so it's off at first. */
@Composable
private fun OnTheDayRow(appViewModel: AppViewModel) {
    val isOn by appViewModel.isBillsOnTheDay.observeAsState(false)

    ButtonRow(
        icon = painterResource(R.drawable.ic_calendar),
        text = stringResource(R.string.bills_on_the_day),
        description = stringResource(R.string.bills_on_the_day_description),
        endContent = {
            Switch(
                modifier = Modifier.scale(0.75f),
                checked = isOn,
                onCheckedChange = appViewModel::setBillsOnTheDay,
            )
        },
        onClick = { appViewModel.setBillsOnTheDay(!isOn) },
    )
}

@Composable
private fun Heading(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.titleMedium,
    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
)

@Composable
private fun howOften(howOften: HowOften) = stringResource(
    when (howOften) {
        HowOften.ONCE -> R.string.bill_once
        HowOften.WEEK -> R.string.bill_every_week
        HowOften.MONTH -> R.string.bill_every_month
        HowOften.YEAR -> R.string.bill_every_year
    }
)

@Composable
private fun was(bill: Bill, was: Bill.Was, money: (BigDecimal) -> String) = stringResource(
    if (bill.amount > was.amount) R.string.bill_went_up else R.string.bill_went_down,
    money((bill.amount - was.amount).abs()),
    prettyDate(was.until.toDate(), pattern = "d MMM yyyy", simplifyIfToday = false),
)

/** What goes off today still counts as to come, because nobody knows at what time it does. */
@Composable
private fun billsSummary(setAside: List<Transaction>, today: LocalDate, money: (BigDecimal) -> String): String {
    val total = money(setAside.total())
    val (toCome, gone) = setAside.partition { it.date.toLocalDate() >= today }

    return when {
        gone.isEmpty() -> stringResource(R.string.bills_set_aside, total)
        toCome.isEmpty() -> stringResource(R.string.bills_all_gone, total)
        else -> stringResource(R.string.bills_to_come, total, money(toCome.total()))
    }
}

/** For the summary of a budget. Tapping it opens the bills, unless the budget is over. */
@Composable
fun BillsCard(
    setAside: List<Transaction>,
    currency: ExtendCurrency,
    today: LocalDate,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val text = billsSummary(setAside, today) { numberFormat(context, it, currency).trim() }
    val content = @Composable {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            Text(stringResource(R.string.bills), style = MaterialTheme.typography.labelMedium)
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }

    if (onClick == null) {
        Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) { content() }
    } else {
        Card(onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) { content() }
    }
}

@Composable
fun BillDialog(
    bill: Bill?,
    /** Names of the others. Two with the same name couldn't be told apart. */
    taken: List<String>,
    currency: ExtendCurrency,
    onSave: (Bill) -> Unit,
    onDelete: () -> Unit = {},
    onClose: () -> Unit,
    /** What a new one starts with. */
    suggestion: Bill? = null,
) {
    val today = dayNow()
    val start = bill ?: suggestion
    var name by remember { mutableStateOf(start?.name.orEmpty()) }
    var amountText by remember {
        mutableStateOf(start?.amount?.takeIf { it.signum() > 0 }?.stripTrailingZeros()?.toPlainString().orEmpty())
    }
    val nextUp = start?.next(today) ?: today.plusDays(1)
    var day by remember { mutableStateOf(nextUp) }
    var howOften by remember { mutableStateOf(start?.howOften ?: HowOften.MONTH) }
    // The ones that are still to come
    var timesText by remember { mutableStateOf(start?.timesLeft(nextUp)?.toString().orEmpty()) }
    val times = timesText.toIntOrNull()?.takeIf { it > 0 && howOften != HowOften.ONCE }
    var isPickingDay by remember { mutableStateOf(false) }
    val amount = readLimit(amountText)
    val isTaken = taken.any { it.trim().equals(name.trim(), ignoreCase = true) }

    AlertDialog(
        modifier = Modifier.imePadding(),
        properties = TYPING_DIALOG,
        onDismissRequest = onClose,
        title = { Text(stringResource(if (bill == null) R.string.bill_add else R.string.bill_change)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.bill_name)) },
                    isError = isTaken,
                    supportingText = if (isTaken) ({ Text(stringResource(R.string.bill_name_taken)) }) else null,
                    singleLine = true,
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { if (AMOUNT.matches(it)) amountText = it },
                    label = { Text(stringResource(R.string.bill_amount)) },
                    suffix = { currency.value?.let { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                TextButton(onClick = { isPickingDay = true }) {
                    Text(stringResource(R.string.bill_goes_off, prettyDate(day.toDate(), pattern = DAY_AND_MONTH)))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HowOften.entries.forEach {
                        FilterChip(
                            selected = howOften == it,
                            onClick = { howOften = it },
                            label = { Text(howOften(it)) },
                        )
                    }
                }
                if (howOften != HowOften.ONCE) OutlinedTextField(
                    value = timesText,
                    onValueChange = { if (TIMES.matches(it)) timesText = it },
                    label = { Text(stringResource(R.string.bill_times)) },
                    supportingText = {
                        Text(
                            if (times == null || amount == null) stringResource(R.string.bill_times_hint)
                            else stringResource(
                                R.string.bill_times_total,
                                numberFormat(LocalContext.current, amount * times.toBigDecimal(), currency).trim(),
                            )
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && !isTaken && amount != null,
                onClick = {
                    // Not moved, so it keeps counting from its first day: the 31st stays the 31st
                    val isNotMoved = bill != null && day == nextUp && howOften == bill.howOften
                    val first = if (isNotMoved) bill!!.first else day
                    // What went off already counts too
                    val before = if (isNotMoved) bill!!.copy(times = null).between(first, day.minusDays(1)).size else 0

                    onSave(Bill(name.trim(), amount!!, first, howOften, times = times?.let { it + before }))
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (bill != null) TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
                TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
            }
        },
    )

    if (isPickingDay) DatePickerDialog(
        initDate = day,
        disableBeforeDate = today,
        onSelect = {
            day = it
            isPickingDay = false
        },
        onClose = { isPickingDay = false },
    )
}
