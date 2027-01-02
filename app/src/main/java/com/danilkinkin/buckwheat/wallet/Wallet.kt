package com.danilkinkin.buckwheat.wallet

import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.ai.AI_SHEET
import com.danilkinkin.buckwheat.analytics.LASTS_SHEET
import com.danilkinkin.buckwheat.analytics.WHOLE_PERIOD_SHEET
import com.danilkinkin.buckwheat.bank.BANK_SHEET
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.Divider
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.bills.BILLS_SHEET
import com.danilkinkin.buckwheat.bills.BillChanges
import com.danilkinkin.buckwheat.bills.billsForNewLastDay
import com.danilkinkin.buckwheat.bills.toSetAside
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.budgets.BUDGETS_SHEET
import com.danilkinkin.buckwheat.budgets.nameOf
import com.danilkinkin.buckwheat.buy.CAN_I_BUY_SHEET
import com.danilkinkin.buckwheat.calendar.CALENDAR_SHEET
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.DayShares
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.RestedBudgetDistributionMethod
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.di.TUTORS
import com.danilkinkin.buckwheat.analytics.ANALYTICS_SHEET
import com.danilkinkin.buckwheat.analytics.PAST_BUDGETS_SHEET
import com.danilkinkin.buckwheat.editor.dateTimeEdit.DatePickerDialog
import com.danilkinkin.buckwheat.goals.GOALS_SHEET
import com.danilkinkin.buckwheat.groups.GROUPS_SHEET
import com.danilkinkin.buckwheat.history.BIN_SHEET
import com.danilkinkin.buckwheat.history.FIND_SPENDS_SHEET
import com.danilkinkin.buckwheat.owed.OWED_SHEET
import com.danilkinkin.buckwheat.payday.PAYDAY_SHEET
import com.danilkinkin.buckwheat.payoff.PAY_OFF_SHEET
import com.danilkinkin.buckwheat.shop.BASKET_SHEET
import com.danilkinkin.buckwheat.swap.SWAP_SHEET
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.*
import com.danilkinkin.buckwheat.whatif.WHAT_IF_SHEET
import java.math.BigDecimal
import java.time.LocalDate
import java.util.*


const val WALLET_SHEET = "wallet"

/** How far back a new budget can start. */
private const val MOST_DAYS_AGO = 31L

@Composable
fun Wallet(
    forceChange: Boolean = false,
    activityResultRegistryOwner: ActivityResultRegistryOwner? = null,
    appViewModel: AppViewModel = hiltViewModel(),
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    onClose: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val localBottomSheetScrollState = LocalBottomSheetScrollState.current

    val budget by spendsViewModel.budget.observeAsState(BigDecimal.ZERO)
    val spent by spendsViewModel.spent.observeAsState(BigDecimal.ZERO)
    val spentFromDailyBudget by spendsViewModel.spentFromDailyBudget.observeAsState(BigDecimal.ZERO)
    var budgetCache by remember {
        mutableStateOf(startingAmount(forceChange, budget, spent + spentFromDailyBudget))
    }
    val startPeriodDate by spendsViewModel.startPeriodDate.observeAsState(Date())
    val finishPeriodDate by spendsViewModel.finishPeriodDate.observeAsState(Date())
    val dateToValue = remember { mutableStateOf(spendsViewModel.finishPeriodDate.value) }
    val currency by spendsViewModel.currency.observeAsState()
    val spends by spendsViewModel.spends.observeAsState()
    val pastBudgets by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val restedBudgetDistributionMethod by spendsViewModel.restedBudgetDistributionMethod.observeAsState()

    val repeat by spendsViewModel.repeat.observeAsState()

    val openConfirmFinishBudgetDialog = remember { mutableStateOf(false) }

    val topUps by spendsViewModel.topUps.observeAsState()

    val bills by spendsViewModel.bills.observeAsState(emptyList())
    val setAside by spendsViewModel.setAside.observeAsState(emptyList())
    val buffer by spendsViewModel.buffer.observeAsState()
    val kept by spendsViewModel.kept.observeAsState(emptyList())
    val shares by spendsViewModel.dayShares.observeAsState(DayShares())
    val finishPeriodActualDate by spendsViewModel.finishPeriodActualDate.observeAsState()
    val bin by spendsViewModel.bin.observeAsState(emptyList())
    val parked by spendsViewModel.parked.observeAsState(emptyList())
    val budgetName by spendsViewModel.budgetName.observeAsState("")
    val isTracking by spendsViewModel.isJustTracking.observeAsState(false)
    var startsOn by remember { mutableStateOf<LocalDate?>(null) }
    var isPickingStart by remember { mutableStateOf(false) }

    if (spends === null) return

    // Fixing a budget on the day it was set up, before logging anything, starts it over.
    // Any later change is a top-up, or money taken out.
    val isNewBudget = forceChange || (
            // Not loaded yet counts as "there may be some", because starting over would delete them
            spends!!.isEmpty() && topUps?.isEmpty() == true && isToday(startPeriodDate)
                    // Starting over would set a bill aside again that isn't to go off this time
                    && setAside.size == bills.toSetAside(
                startPeriodDate.toLocalDate(), (finishPeriodDate ?: startPeriodDate).toLocalDate()
            ).size
                    // The same for what was kept back, when some of it is used
                    && kept.total().compareTo(buffer ?: BigDecimal.ZERO) == 0
            )

    val navigationBarHeight = LocalWindowInsets.current.calculateBottomPadding()
        .coerceAtLeast(16.dp)

    val isChange = (
            budgetCache != budget
                    || dateToValue.value != finishPeriodDate
            )

    var isEdit by remember(startPeriodDate, finishPeriodDate, forceChange) {
        mutableStateOf(
            (finishPeriodDate !== null && isSameDay(
                startPeriodDate.time,
                finishPeriodDate!!.time
            ))
                    || forceChange
        )
    }

    val offset = with(LocalDensity.current) { 50.dp.toPx().toInt() }

    Surface(Modifier.padding(top = localBottomSheetScrollState.topPadding)) {
        Column {
            val days = if (dateToValue.value !== null) {
                countDaysToToday(dateToValue.value!!)
            } else {
                0
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (!forceChange && isEdit) {
                    IconButton(
                        onClick = {
                            isEdit = false
                            // Forget what was typed, or the next edit would save it unseen
                            budgetCache = budget
                            dateToValue.value = finishPeriodDate
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.cancel_editing),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
                Spacer(Modifier.weight(1F))
                Text(
                    text = if (isChange || isEdit) {
                        stringResource(R.string.wallet_edit_title)
                    } else {
                        if (parked.isEmpty()) stringResource(R.string.wallet_title) else nameOf(budgetName)
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.weight(1F))
                if (!isEdit) {
                    IconButton(
                        onClick = { isEdit = true },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit),
                            contentDescription = stringResource(R.string.change_budget),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }
            Column(
                modifier = Modifier
                    // Before the scroll, so everything can be scrolled clear of the keyboard
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = navigationBarHeight)
            ) {
                AnimatedContent(
                    targetState = isEdit,
                    transitionSpec = {
                        if (targetState && !initialState) {
                            (slideInHorizontally(
                                tween(durationMillis = 150)
                            ) { offset } + fadeIn(
                                tween(durationMillis = 150)
                            )).togetherWith(slideOutHorizontally(
                                tween(durationMillis = 150)
                            ) { -offset } + fadeOut(
                                tween(durationMillis = 150)
                            ))
                        } else {
                            (slideInHorizontally(
                                tween(durationMillis = 150)
                            ) { -offset } + fadeIn(
                                tween(durationMillis = 150)
                            )).togetherWith(slideOutHorizontally(
                                tween(durationMillis = 150)
                            ) { offset } + fadeOut(
                                tween(durationMillis = 150)
                            ))
                        }.using(
                            SizeTransform(
                                clip = true,
                                sizeAnimationSpec = { _, _ -> tween(durationMillis = 350) }
                            )
                        )
                    }
                ) { targetIsEdit ->
                    if (targetIsEdit) {
                        BudgetConstructor(
                            appViewModel = appViewModel,
                            spendsViewModel = spendsViewModel,
                            forceChange = forceChange,
                            onChange = { newBudget, finishDate ->
                                budgetCache = newBudget
                                dateToValue.value = finishDate
                            }
                        )
                    } else {
                        BudgetSummary(
                            appViewModel = appViewModel,
                            spendsViewModel = spendsViewModel,
                            onEdit = {
                                isEdit = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        )
                    }
                }
                val leftOverCaption = when (restedBudgetDistributionMethod) {
                    RestedBudgetDistributionMethod.ASK, null -> stringResource(R.string.always_ask)
                    RestedBudgetDistributionMethod.REST -> stringResource(R.string.method_split_to_rest_days_title)
                    RestedBudgetDistributionMethod.ADD_TODAY -> stringResource(R.string.method_add_to_current_day_title)
                }
                val currencyCaption = when (currency?.type) {
                    ExtendCurrency.Type.FROM_LIST -> Currency.getInstance(currency!!.value).let {
                        "${it.displayName.titleCase()} (${it.symbol})"
                    }
                    ExtendCurrency.Type.CUSTOM -> currency!!.value!!
                    else -> ""
                }
                fun open(sheet: String) = appViewModel.openSheet(PathState(sheet))

                // While a budget is set up, only what changes its sums
                if (isEdit || isChange) {
                    ButtonRow(
                        icon = painterResource(R.drawable.ic_directions),
                        text = stringResource(R.string.rest_label),
                        onClick = { open(DEFAULT_RECALC_BUDGET_CHOOSER) },
                        endCaption = leftOverCaption,
                    )
                    ButtonRow(
                        icon = painterResource(R.drawable.ic_calendar),
                        text = stringResource(R.string.days_sheet),
                        onClick = { open(DAYS_SHEET) },
                    )
                    // Two budgets can't have the same day
                    val firstFreeDay = if (!forceChange) startPeriodDate.toLocalDate() else
                        (finishPeriodActualDate ?: finishPeriodDate)?.toLocalDate()?.plusDays(1)
                            ?: dayNow().minusDays(MOST_DAYS_AGO)
                    if (isEdit && forceChange && firstFreeDay < dayNow()) ButtonRow(
                        icon = painterResource(R.drawable.ic_arrow_right),
                        text = stringResource(R.string.starts_on),
                        onClick = { isPickingStart = true },
                        endCaption = startsOn?.let {
                            prettyDate(it.toDate(), pattern = "d MMM", simplifyIfToday = false)
                        } ?: stringResource(R.string.today),
                    )
                    if (isPickingStart) DatePickerDialog(
                        initDate = startsOn ?: dayNow(),
                        disableBeforeDate = maxOf(firstFreeDay, dayNow().minusDays(MOST_DAYS_AGO)),
                        disableAfterDate = dayNow(),
                        onSelect = {
                            startsOn = it.takeIf { day -> day < dayNow() }
                            isPickingStart = false
                        },
                        onClose = { isPickingStart = false },
                    )
                    ButtonRow(
                        icon = painterResource(R.drawable.ic_bill),
                        text = stringResource(R.string.bills),
                        onClick = { open(BILLS_SHEET) },
                    )
                    ButtonRow(
                        icon = painterResource(R.drawable.ic_currency),
                        text = stringResource(R.string.in_currency_label),
                        onClick = { open(CURRENCY_EDITOR) },
                        endCaption = currencyCaption,
                    )
                    if (spends!!.isNotEmpty() || pastBudgets.isNotEmpty()) {
                        ButtonRow(
                            icon = painterResource(R.drawable.ic_search),
                            text = stringResource(R.string.find_spends),
                            onClick = {
                                appViewModel.openSheet(PathState(FIND_SPENDS_SHEET))
                            },
                        )
                    }
                    if (pastBudgets.isNotEmpty()) {
                        ButtonRow(
                            icon = painterResource(R.drawable.ic_calendar),
                            text = stringResource(R.string.past_budgets),
                            onClick = {
                                appViewModel.openSheet(PathState(PAST_BUDGETS_SHEET))
                            },
                        )
                    }
                }
                AnimatedVisibility(
                    visible = !isChange && !isEdit,
                    enter = fadeIn(
                        tween(durationMillis = 350)
                    ) + expandVertically(
                        expandFrom = Alignment.Bottom,
                        animationSpec = tween(durationMillis = 350)
                    ),
                    exit = fadeOut(
                        tween(durationMillis = 350)
                    ) + shrinkVertically(
                        shrinkTowards = Alignment.Bottom,
                        animationSpec = tween(durationMillis = 350)
                    ),
                ) {
                    Column {
                        val exportCSVLaunch = rememberExportCSV(
                            appViewModel = appViewModel,
                            spendsViewModel = spendsViewModel,
                            activityResultRegistryOwner = activityResultRegistryOwner
                        )
                        val hasSpends = spends!!.isNotEmpty()
                        fun money(amount: BigDecimal) =
                            amount.takeIf { it.signum() > 0 }?.let { numberFormat(context, it, currency!!).trim() }

                        BudgetMenu(
                            listOf(
                                MenuGroup(
                                    R.string.menu_buying,
                                    listOfNotNull(
                                        MenuRow(R.drawable.ic_buy, R.string.can_i_buy, R.string.can_i_buy_words) {
                                            open(CAN_I_BUY_SHEET)
                                        }.takeIf { !isTracking },
                                        MenuRow(R.drawable.ic_directions, R.string.what_if, R.string.what_if_words) {
                                            open(WHAT_IF_SHEET)
                                        }.takeIf { !isTracking },
                                        MenuRow(R.drawable.ic_basket, R.string.basket, R.string.basket_words) {
                                            open(BASKET_SHEET)
                                        },
                                    ),
                                ),
                                MenuGroup(
                                    R.string.menu_aside,
                                    listOf(
                                        MenuRow(R.drawable.ic_money, R.string.payday, R.string.payday_words) {
                                            open(PAYDAY_SHEET)
                                        },
                                        MenuRow(
                                            R.drawable.ic_bill, R.string.bills, R.string.bills_words, money(setAside.total()),
                                        ) { open(BILLS_SHEET) },
                                        MenuRow(R.drawable.ic_goal, R.string.goals) { open(GOALS_SHEET) },
                                        MenuRow(R.drawable.ic_people, R.string.owed, R.string.owed_words) { open(OWED_SHEET) },
                                        MenuRow(R.drawable.ic_arrow_down, R.string.pay_off, R.string.pay_off_words) {
                                            open(PAY_OFF_SHEET)
                                        },
                                    ),
                                ),
                                MenuGroup(
                                    R.string.menu_back,
                                    listOfNotNull(
                                        MenuRow(R.drawable.ic_analytics, R.string.view_analytics, R.string.view_analytics_words) {
                                            open(ANALYTICS_SHEET)
                                        }.takeIf { hasSpends },
                                        MenuRow(R.drawable.ic_calendar, R.string.whole_period) { open(WHOLE_PERIOD_SHEET) },
                                        MenuRow(R.drawable.ic_calendar, R.string.calendar, R.string.calendar_words) {
                                            open(CALENDAR_SHEET)
                                        },
                                        MenuRow(R.drawable.ic_search, R.string.find_spends, R.string.find_spends_words) {
                                            open(FIND_SPENDS_SHEET)
                                        }.takeIf { hasSpends || pastBudgets.isNotEmpty() },
                                        MenuRow(R.drawable.ic_label, R.string.groups, R.string.groups_words) {
                                            open(GROUPS_SHEET)
                                        },
                                        MenuRow(R.drawable.ic_clock, R.string.lasts, R.string.lasts_words) {
                                            open(LASTS_SHEET)
                                        }.takeIf { hasSpends || pastBudgets.isNotEmpty() },
                                        MenuRow(R.drawable.ic_calendar, R.string.past_budgets, R.string.past_budgets_words) {
                                            open(PAST_BUDGETS_SHEET)
                                        }.takeIf { pastBudgets.isNotEmpty() },
                                        MenuRow(R.drawable.ic_delete_forever, R.string.bin, R.string.bin_words) {
                                            open(BIN_SHEET)
                                        }.takeIf { bin.isNotEmpty() },
                                    ),
                                ),
                                MenuGroup(
                                    R.string.menu_this_budget,
                                    listOfNotNull(
                                        MenuRow(R.drawable.ic_directions, R.string.rest_label, caption = leftOverCaption) {
                                            open(DEFAULT_RECALC_BUDGET_CHOOSER)
                                        }.takeIf { !isTracking },
                                        MenuRow(
                                            R.drawable.ic_autorenew, R.string.repeat, R.string.repeat_words, repeatLabel(repeat),
                                        ) { open(REPEAT_SHEET) }.takeIf { !isTracking },
                                        MenuRow(
                                            R.drawable.ic_calendar, R.string.days_sheet, R.string.days_sheet_words, money(kept.total()),
                                        ) { open(DAYS_SHEET) },
                                        MenuRow(R.drawable.ic_money, R.string.bank, R.string.bank_words) { open(BANK_SHEET) }
                                            .takeIf { !isTracking },
                                        MenuRow(
                                            R.drawable.ic_currency, R.string.in_currency_label, caption = currencyCaption,
                                        ) { open(CURRENCY_EDITOR) },
                                        MenuRow(
                                            R.drawable.ic_balance_wallet, R.string.budgets, R.string.budgets_words,
                                            if (parked.isEmpty()) null else (parked.size + 1).toString(),
                                        ) { open(BUDGETS_SHEET) },
                                    ),
                                ),
                                MenuGroup(
                                    R.string.menu_take_along,
                                    listOf(
                                        MenuRow(R.drawable.ic_file_download, R.string.export_to_csv, R.string.export_words) {
                                            exportCSVLaunch()
                                        },
                                        MenuRow(R.drawable.ic_people, R.string.swap, R.string.swap_words) { open(SWAP_SHEET) },
                                        MenuRow(R.drawable.ic_ai, R.string.ai, R.string.ai_words) { open(AI_SHEET) },
                                    ),
                                ),
                            )
                        )

                        CompositionLocalProvider(
                            LocalContentColor provides MaterialTheme.colorScheme.error
                        ) {
                            ButtonRow(
                                icon = painterResource(R.drawable.ic_close),
                                text = stringResource(R.string.finish_early),
                                onClick = {
                                    openConfirmFinishBudgetDialog.value = true
                                }
                            )
                        }
                    }
                }
                AnimatedVisibility(
                    visible = isChange || isEdit,
                    enter = fadeIn(
                        tween(durationMillis = 350)
                    ) + expandVertically(
                        expandFrom = Alignment.Bottom,
                        animationSpec = tween(durationMillis = 350)
                    ),
                    exit = fadeOut(
                        tween(durationMillis = 350)
                    ) + shrinkVertically(
                        shrinkTowards = Alignment.Bottom,
                        animationSpec = tween(durationMillis = 350)
                    ),
                ) {
                    Column {
                        Divider()
                        val lastDay = dateToValue.value?.toLocalDate() ?: dayNow()
                        val billChanges = if (isNewBudget) {
                            BillChanges(add = bills.toSetAside(startsOn ?: dayNow(), lastDay), drop = emptyList())
                        } else {
                            billsForNewLastDay(
                                bills, setAside, (finishPeriodDate ?: Date()).toLocalDate(), lastDay,
                            )
                        }
                        val billsChange = billChanges.add.total() - billChanges.drop.total()
                        val forBills = if (isNewBudget) billsChange else setAside.total() + billsChange

                        // A budget that's running has it in what's spent
                        val keptBack = if (isNewBudget) buffer ?: BigDecimal.ZERO else kept.total()

                        Total(
                            // Today's amount is worked out before today's spending
                            budget = (if (isNewBudget) budgetCache - keptBack else budgetCache - spent) - billsChange,
                            keptBack = keptBack,
                            shares = shares,
                            lastDay = lastDay,
                            forBills = forBills,
                            topUp = if (isNewBudget) BigDecimal.ZERO else budgetCache - budget,
                            days = days,
                            currency = currency!!,
                        )
                        Button(
                            onClick = {
                                spendsViewModel.changeDisplayCurrency(currency!!)

                                if (!isNewBudget) {
                                    spendsViewModel.changeBudget(budgetCache, dateToValue.value!!)
                                } else {
                                    spendsViewModel.setBudget(budgetCache, dateToValue.value!!, startsOn)
                                    appViewModel.activateTutorial(TUTORS.OPEN_WALLET)
                                }

                                onClose()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(60.dp)
                                .padding(horizontal = 16.dp),
                            enabled = dateToValue.value !== null && countDaysToToday(dateToValue.value!!) > 0 && budgetCache > BigDecimal(
                                0
                            ) && (!isNewBudget || budgetCache > forBills + keptBack)
                        ) {
                            Text(
                                text = if (!isNewBudget) {
                                    stringResource(R.string.change_budget)
                                } else {
                                    stringResource(R.string.apply)
                                },
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_forward),
                                contentDescription = null,
                            )
                        }
                    }
                }

                if (forceChange) ButtonRow(
                    icon = painterResource(R.drawable.ic_analytics),
                    text = stringResource(R.string.just_track),
                    description = stringResource(R.string.just_track_description),
                    onClick = {
                        spendsViewModel.startTracking()
                        onClose()
                    },
                )
            }
        }
    }

    if (openConfirmFinishBudgetDialog.value) {
        ConfirmFinishEarlyDialog(
            onConfirm = {
                spendsViewModel.finishBudget()

                onClose()
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            },
            onClose = { openConfirmFinishBudgetDialog.value = false },
        )
    }
}

@Preview
@Composable
fun PreviewWallet() {
    BuckwheatTheme {
        Wallet()
    }
}
