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
import com.danilkinkin.buckwheat.ai.AiRow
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
import com.danilkinkin.buckwheat.history.FIND_SPENDS_SHEET
import com.danilkinkin.buckwheat.owed.OWED_SHEET
import com.danilkinkin.buckwheat.shop.BASKET_SHEET
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.*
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
                // These are all about how a budget is divided
                val isDivided = isEdit || !isTracking
                if (isDivided) ButtonRow(
                    icon = painterResource(R.drawable.ic_directions),
                    text = stringResource(R.string.rest_label),
                    onClick = {
                        appViewModel.openSheet(PathState(DEFAULT_RECALC_BUDGET_CHOOSER))
                    },
                    endCaption = when (restedBudgetDistributionMethod) {
                        RestedBudgetDistributionMethod.ASK, null -> stringResource(
                            R.string.always_ask
                        )
                        RestedBudgetDistributionMethod.REST -> stringResource(
                            R.string.method_split_to_rest_days_title
                        )
                        RestedBudgetDistributionMethod.ADD_TODAY -> stringResource(
                            R.string.method_add_to_current_day_title
                        )
                    },
                )
                if (!isEdit && !isTracking) ButtonRow(
                    icon = painterResource(R.drawable.ic_autorenew),
                    text = stringResource(R.string.repeat),
                    onClick = {
                        appViewModel.openSheet(PathState(REPEAT_SHEET))
                    },
                    endCaption = repeatLabel(repeat),
                )
                ButtonRow(
                    icon = painterResource(R.drawable.ic_calendar),
                    text = stringResource(R.string.days_sheet),
                    onClick = { appViewModel.openSheet(PathState(DAYS_SHEET)) },
                    endCaption = kept.total().takeIf { it.signum() > 0 && !isEdit }
                        ?.let { numberFormat(context, it, currency!!).trim() },
                )
                // Two budgets can't have the same day
                val firstFreeDay = if (!forceChange) startPeriodDate.toLocalDate() else
                    (finishPeriodActualDate ?: finishPeriodDate)?.toLocalDate()?.plusDays(1)
                        ?: LocalDate.now().minusDays(MOST_DAYS_AGO)
                if (isEdit && forceChange && firstFreeDay < LocalDate.now()) ButtonRow(
                    icon = painterResource(R.drawable.ic_arrow_right),
                    text = stringResource(R.string.starts_on),
                    onClick = { isPickingStart = true },
                    endCaption = startsOn?.let {
                        prettyDate(it.toDate(), pattern = "d MMM", simplifyIfToday = false)
                    } ?: stringResource(R.string.today),
                )
                if (isPickingStart) DatePickerDialog(
                    initDate = startsOn ?: LocalDate.now(),
                    disableBeforeDate = maxOf(firstFreeDay, LocalDate.now().minusDays(MOST_DAYS_AGO)),
                    disableAfterDate = LocalDate.now(),
                    onSelect = {
                        startsOn = it.takeIf { day -> day < LocalDate.now() }
                        isPickingStart = false
                    },
                    onClose = { isPickingStart = false },
                )
                ButtonRow(
                    icon = painterResource(R.drawable.ic_bill),
                    text = stringResource(R.string.bills),
                    onClick = { appViewModel.openSheet(PathState(BILLS_SHEET)) },
                    endCaption = setAside.total().takeIf { it.signum() > 0 && !isEdit }
                        ?.let { numberFormat(context, it, currency!!).trim() },
                )
                ButtonRow(
                    icon = painterResource(R.drawable.ic_currency),
                    text = stringResource(R.string.in_currency_label),
                    onClick = {
                        appViewModel.openSheet(PathState(CURRENCY_EDITOR))
                    },
                    endCaption = when (currency?.type) {
                        ExtendCurrency.Type.FROM_LIST -> "${
                            Currency.getInstance(
                                currency!!.value
                            ).displayName.titleCase()
                        } (${
                            Currency.getInstance(
                                currency!!.value
                            ).symbol
                        })"
                        ExtendCurrency.Type.CUSTOM -> currency!!.value!!
                        else -> ""
                    },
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
                        ButtonRow(
                            icon = painterResource(R.drawable.ic_balance_wallet),
                            text = stringResource(R.string.budgets),
                            onClick = { appViewModel.openSheet(PathState(BUDGETS_SHEET)) },
                            endCaption = if (parked.isEmpty()) null else (parked.size + 1).toString(),
                        )
                        if (!isTracking) ButtonRow(
                            icon = painterResource(R.drawable.ic_buy),
                            text = stringResource(R.string.can_i_buy),
                            onClick = { appViewModel.openSheet(PathState(CAN_I_BUY_SHEET)) },
                        )
                        if (!isTracking) ButtonRow(
                            icon = painterResource(R.drawable.ic_money),
                            text = stringResource(R.string.bank),
                            onClick = { appViewModel.openSheet(PathState(BANK_SHEET)) },
                        )
                        ButtonRow(
                            icon = painterResource(R.drawable.ic_goal),
                            text = stringResource(R.string.goals),
                            onClick = { appViewModel.openSheet(PathState(GOALS_SHEET)) },
                        )
                        ButtonRow(
                            icon = painterResource(R.drawable.ic_people),
                            text = stringResource(R.string.owed),
                            onClick = { appViewModel.openSheet(PathState(OWED_SHEET)) },
                        )
                        ButtonRow(
                            icon = painterResource(R.drawable.ic_basket),
                            text = stringResource(R.string.basket),
                            onClick = { appViewModel.openSheet(PathState(BASKET_SHEET)) },
                        )
                        ButtonRow(
                            icon = painterResource(R.drawable.ic_calendar),
                            text = stringResource(R.string.whole_period),
                            onClick = {
                                appViewModel.openSheet(PathState(WHOLE_PERIOD_SHEET))
                            }
                        )
                        if (spends!!.isNotEmpty()) {
                            ButtonRow(
                                icon = painterResource(R.drawable.ic_analytics),
                                text = stringResource(R.string.view_analytics),
                                onClick = {
                                    appViewModel.openSheet(PathState(ANALYTICS_SHEET))
                                }
                            )
                        }

                        val exportCSVLaunch = rememberExportCSV(
                            appViewModel = appViewModel,
                            spendsViewModel = spendsViewModel,
                            activityResultRegistryOwner = activityResultRegistryOwner
                        )

                        ButtonRow(
                            icon = painterResource(R.drawable.ic_file_download),
                            text = stringResource(R.string.export_to_csv),
                            onClick = { exportCSVLaunch() }
                        )
                        AiRow(appViewModel)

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
                        val lastDay = dateToValue.value?.toLocalDate() ?: LocalDate.now()
                        val billChanges = if (isNewBudget) {
                            BillChanges(add = bills.toSetAside(startsOn ?: LocalDate.now(), lastDay), drop = emptyList())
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
