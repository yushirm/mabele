package com.danilkinkin.buckwheat.home

import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.runtime.*
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.ai.AI_SHEET
import com.danilkinkin.buckwheat.ai.AiSheet
import com.danilkinkin.buckwheat.ai.CHECK_LIST_SHEET
import com.danilkinkin.buckwheat.ai.CheckListSheet
import com.danilkinkin.buckwheat.analytics.LASTS_SHEET
import com.danilkinkin.buckwheat.analytics.LastsSheet
import com.danilkinkin.buckwheat.analytics.SPENDS_IN_SHEET
import com.danilkinkin.buckwheat.analytics.SPENDS_IN_SPENDS
import com.danilkinkin.buckwheat.analytics.SPENDS_IN_TITLE
import com.danilkinkin.buckwheat.analytics.SUMMARY_CARDS_SHEET
import com.danilkinkin.buckwheat.analytics.SUMMARY_PICTURE_SHEET
import com.danilkinkin.buckwheat.analytics.SpendsIn
import com.danilkinkin.buckwheat.analytics.SummaryCardsSheet
import com.danilkinkin.buckwheat.analytics.SummaryPictureSheet
import com.danilkinkin.buckwheat.analytics.WHOLE_PERIOD_SHEET
import com.danilkinkin.buckwheat.analytics.WholePeriod
import com.danilkinkin.buckwheat.bank.BANK_SHEET
import com.danilkinkin.buckwheat.bank.BankSheet
import com.danilkinkin.buckwheat.base.BottomSheetWrapper
import com.danilkinkin.buckwheat.bills.BILLS_SHEET
import com.danilkinkin.buckwheat.bills.BillsSheet
import com.danilkinkin.buckwheat.budgets.BUDGETS_SHEET
import com.danilkinkin.buckwheat.budgets.BudgetsSheet
import com.danilkinkin.buckwheat.buy.CAN_I_BUY_SHEET
import com.danilkinkin.buckwheat.buy.CanIBuySheet
import com.danilkinkin.buckwheat.calendar.CALENDAR_SHEET
import com.danilkinkin.buckwheat.calendar.CalendarSheet
import com.danilkinkin.buckwheat.calories.CALORIES_SHEET
import com.danilkinkin.buckwheat.calories.CaloriesSheet
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.editor.toolbar.DEBUG_MENU_SHEET
import com.danilkinkin.buckwheat.editor.toolbar.DebugMenu
import com.danilkinkin.buckwheat.editor.toolbar.restBudgetPill.BUDGET_IS_OVER_DESCRIPTION_SHEET
import com.danilkinkin.buckwheat.editor.toolbar.restBudgetPill.BudgetIsOverDescription
import com.danilkinkin.buckwheat.editor.toolbar.restBudgetPill.NEW_DAY_BUDGET_DESCRIPTION_SHEET
import com.danilkinkin.buckwheat.editor.toolbar.restBudgetPill.NewDayBudgetDescription
import com.danilkinkin.buckwheat.effects.Confetti
import com.danilkinkin.buckwheat.analytics.ANALYTICS_SHEET
import com.danilkinkin.buckwheat.analytics.Analytics
import com.danilkinkin.buckwheat.analytics.PAST_BUDGETS_SHEET
import com.danilkinkin.buckwheat.analytics.PAST_BUDGET_ARG
import com.danilkinkin.buckwheat.analytics.PAST_BUDGET_SHEET
import com.danilkinkin.buckwheat.analytics.PastBudgetDetails
import com.danilkinkin.buckwheat.analytics.PastBudgets
import com.danilkinkin.buckwheat.analytics.VIEWER_HISTORY_SHEET
import com.danilkinkin.buckwheat.analytics.ViewerHistory
import com.danilkinkin.buckwheat.goals.GOALS_SHEET
import com.danilkinkin.buckwheat.goals.GoalsSheet
import com.danilkinkin.buckwheat.groups.GROUPS_SHEET
import com.danilkinkin.buckwheat.groups.GroupsSheet
import com.danilkinkin.buckwheat.history.BIN_SHEET
import com.danilkinkin.buckwheat.history.BinSheet
import com.danilkinkin.buckwheat.history.FIND_SPENDS_SHEET
import com.danilkinkin.buckwheat.history.FindSpends
import com.danilkinkin.buckwheat.history.UNTAGGED_SHEET
import com.danilkinkin.buckwheat.history.UntaggedSheet
import com.danilkinkin.buckwheat.onboarding.ON_BOARDING_SHEET
import com.danilkinkin.buckwheat.onboarding.Onboarding
import com.danilkinkin.buckwheat.owed.OWED_SHEET
import com.danilkinkin.buckwheat.owed.OwedSheet
import com.danilkinkin.buckwheat.payday.PAYDAY_SHEET
import com.danilkinkin.buckwheat.payday.PaydaySheet
import com.danilkinkin.buckwheat.payoff.PAY_OFF_SHEET
import com.danilkinkin.buckwheat.payoff.PayOffSheet
import com.danilkinkin.buckwheat.quick.QUICK_SHEET
import com.danilkinkin.buckwheat.quick.QuickSheet
import com.danilkinkin.buckwheat.recalcBudget.RECALCULATE_DAILY_BUDGET_SHEET
import com.danilkinkin.buckwheat.recalcBudget.RecalcBudget
import com.danilkinkin.buckwheat.settings.*
import com.danilkinkin.buckwheat.shop.BASKET_SHEET
import com.danilkinkin.buckwheat.shop.BasketSheet
import com.danilkinkin.buckwheat.shop.CHEAPER_SHEET
import com.danilkinkin.buckwheat.shop.CheaperSheet
import com.danilkinkin.buckwheat.swap.SWAP_SHEET
import com.danilkinkin.buckwheat.swap.SwapSheet
import com.danilkinkin.buckwheat.wallet.*
import com.danilkinkin.buckwheat.whatif.WHAT_IF_SHEET
import com.danilkinkin.buckwheat.whatif.WhatIfSheet
import com.danilkinkin.buckwheat.whatsnew.WHATS_NEW_SHEET
import com.danilkinkin.buckwheat.whatsnew.WhatsNewSheet
import com.danilkinkin.buckwheat.year.YEAR_SHEET
import com.danilkinkin.buckwheat.year.YearSheet
import kotlinx.coroutines.launch
import java.util.*

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun BottomSheets(
    activityResultRegistryOwner: ActivityResultRegistryOwner?,
    appViewModel: AppViewModel = hiltViewModel(),
    spendsViewModel: SpendsViewModel = hiltViewModel(),
) {
    val isDebug = appViewModel.isDebug.observeAsState(false)
    val coroutineScope = rememberCoroutineScope()

    val requireSetBudget by spendsViewModel.requireSetBudget.observeAsState(false)
    val periodFinished by spendsViewModel.periodFinished.observeAsState(false)

    BottomSheetWrapper(
        name = WALLET_SHEET,
        cancelable = !requireSetBudget && !periodFinished,
        // There's no budget to go back to, only what was open before this
        onBack = {
            appViewModel.openSheet(PathState(if (requireSetBudget) ON_BOARDING_SHEET else ANALYTICS_SHEET))
            appViewModel.closeSheet(WALLET_SHEET)
        },
    ) { state ->
        Wallet(
            forceChange = periodFinished || requireSetBudget,
            activityResultRegistryOwner = activityResultRegistryOwner,
            onClose = {
                coroutineScope.launch {
                    state.hide()
                }
            }
        )
    }

    BottomSheetWrapper(
        name = DEFAULT_RECALC_BUDGET_CHOOSER,
    ) { state ->
        DefaultRecalcBudgetChooser(
            onClose = {
                coroutineScope.launch {
                    state.hide()
                }
            }
        )
    }

    BottomSheetWrapper(name = REPEAT_SHEET) {
        RepeatChooser(spendsViewModel = spendsViewModel)
    }

    BottomSheetWrapper(
        name = CURRENCY_EDITOR,
    ) { state ->
        CurrencyEditor(
            onClose = {
                coroutineScope.launch {
                    state.hide()
                }
            }
        )
    }

    BottomSheetWrapper(
        name = FINISH_DATE_SELECTOR_SHEET,
    ) { state ->
        FinishDateSelector(
            selectDate = state.args["initialDate"] as Date?,
            onBackPressed = {
                coroutineScope.launch {
                    state.hide()
                }
            },
            onApply = {
                coroutineScope.launch {
                    state.hide(mapOf("finishDate" to it))
                }
            },
        )
    }

    BottomSheetWrapper(
        name = SETTINGS_SHEET,
    ) { state ->
        Settings(
            activityResultRegistryOwner = activityResultRegistryOwner,
            onTriedWidget = {
                coroutineScope.launch { state.callback(emptyMap()) }
            }
        )
    }

    BottomSheetWrapper(
        name = RECALCULATE_DAILY_BUDGET_SHEET,
        cancelable = false,
    ) { state ->
        RecalcBudget(
            onClose = {
                coroutineScope.launch { state.hide() }
            }
        )
    }

    BottomSheetWrapper(
        name = ANALYTICS_SHEET,
        cancelable = !periodFinished,
    ) { state ->
        Analytics(
            activityResultRegistryOwner = activityResultRegistryOwner,
            onCreateNewPeriod = {
                appViewModel.openSheet(PathState(WALLET_SHEET))
            },
            onClose = {
                coroutineScope.launch { state.hide() }
            },
        )
    }

    // These open from the summary
    BottomSheetWrapper(name = SUMMARY_CARDS_SHEET) {
        SummaryCardsSheet(appViewModel)
    }

    BottomSheetWrapper(name = SUMMARY_PICTURE_SHEET) {
        SummaryPictureSheet(spendsViewModel)
    }

    BottomSheetWrapper(name = GROUPS_SHEET) {
        GroupsSheet(spendsViewModel)
    }

    BottomSheetWrapper(name = PAYDAY_SHEET) {
        PaydaySheet(spendsViewModel, appViewModel)
    }

    BottomSheetWrapper(name = FIND_SPENDS_SHEET) {
        FindSpends(spendsViewModel = spendsViewModel)
    }

    // Opens from finding a spend, so it comes after it
    BottomSheetWrapper(name = UNTAGGED_SHEET) {
        UntaggedSheet(spendsViewModel, appViewModel)
    }

    BottomSheetWrapper(name = BIN_SHEET) {
        BinSheet(spendsViewModel, appViewModel)
    }

    BottomSheetWrapper(name = PAY_OFF_SHEET) {
        PayOffSheet(spendsViewModel)
    }

    BottomSheetWrapper(name = LASTS_SHEET) {
        LastsSheet(spendsViewModel)
    }

    BottomSheetWrapper(name = CALENDAR_SHEET) {
        CalendarSheet(spendsViewModel)
    }

    BottomSheetWrapper(name = WHOLE_PERIOD_SHEET) {
        WholePeriod(spendsViewModel = spendsViewModel)
    }

    BottomSheetWrapper(name = BILLS_SHEET) {
        BillsSheet(spendsViewModel, appViewModel, activityResultRegistryOwner)
    }

    BottomSheetWrapper(name = DAYS_SHEET) {
        DaysSheet(spendsViewModel, appViewModel)
    }

    BottomSheetWrapper(name = BUDGETS_SHEET) {
        BudgetsSheet(spendsViewModel, appViewModel)
    }

    BottomSheetWrapper(name = SWAP_SHEET) {
        SwapSheet(spendsViewModel, appViewModel, activityResultRegistryOwner)
    }

    BottomSheetWrapper(name = BANK_SHEET) {
        BankSheet(spendsViewModel, appViewModel)
    }

    BottomSheetWrapper(name = QUICK_SHEET) {
        QuickSheet(spendsViewModel, appViewModel)
    }

    BottomSheetWrapper(name = GOALS_SHEET) {
        GoalsSheet(spendsViewModel, appViewModel)
    }

    BottomSheetWrapper(name = OWED_SHEET) {
        OwedSheet(spendsViewModel, appViewModel)
    }

    BottomSheetWrapper(name = BASKET_SHEET) {
        BasketSheet(spendsViewModel = spendsViewModel, appViewModel = appViewModel)
    }

    BottomSheetWrapper(name = CHEAPER_SHEET) {
        CheaperSheet(spendsViewModel)
    }

    BottomSheetWrapper(name = CALORIES_SHEET) {
        CaloriesSheet(appViewModel = appViewModel)
    }

    BottomSheetWrapper(name = CAN_I_BUY_SHEET) {
        CanIBuySheet(spendsViewModel = spendsViewModel, appViewModel = appViewModel)
    }

    BottomSheetWrapper(name = WHAT_IF_SHEET) {
        WhatIfSheet(spendsViewModel)
    }

    BottomSheetWrapper(name = AI_SHEET) {
        AiSheet(activityResultRegistryOwner = activityResultRegistryOwner)
    }

    // Opens over the sheet above, or by itself when a list is shared with the app
    BottomSheetWrapper(name = CHECK_LIST_SHEET) {
        CheckListSheet()
    }

    BottomSheetWrapper(name = PAST_BUDGETS_SHEET) { state ->
        PastBudgets(
            onClose = {
                coroutineScope.launch { state.hide() }
            }
        )
    }

    // After the sheet it opens from, because a later one is drawn on top
    BottomSheetWrapper(name = YEAR_SHEET) {
        YearSheet(spendsViewModel, appViewModel)
    }

    BottomSheetWrapper(name = PAST_BUDGET_SHEET) { state ->
        // Missing when Android restarts the app in the background. The sheet then closes itself.
        val budget = state.args[PAST_BUDGET_ARG] as PastBudget?

        if (budget !== null) {
            PastBudgetDetails(
                budget = budget,
                activityResultRegistryOwner = activityResultRegistryOwner,
                onClose = {
                    coroutineScope.launch { state.hide() }
                }
            )
        }
    }

    // Opens over the current budget's summary and over a past budget, so it comes after both
    BottomSheetWrapper(name = VIEWER_HISTORY_SHEET) {
        ViewerHistory(
            pastBudget = it.args[PAST_BUDGET_ARG] as PastBudget?,
            onClose = {
                coroutineScope.launch { it.hide() }
            }
        )
    }

    // Opens over every sheet with a bar in it
    BottomSheetWrapper(name = SPENDS_IN_SHEET) { state ->
        val title = state.args[SPENDS_IN_TITLE] as String?
        val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())

        // Missing when Android restarts the app in the background
        @Suppress("UNCHECKED_CAST")
        SpendsIn(title.orEmpty(), (state.args[SPENDS_IN_SPENDS] as List<Transaction>?).orEmpty(), currency)
    }

    BottomSheetWrapper(name = WHATS_NEW_SHEET) {
        WhatsNewSheet()
    }

    BottomSheetWrapper(
        name = ON_BOARDING_SHEET,
        cancelable = false,
    ) { state ->
        Onboarding(
            activityResultRegistryOwner = activityResultRegistryOwner,
            onSetBudget = {
                spendsViewModel.startWithPhoneCurrency()
                appViewModel.openSheet(PathState(WALLET_SHEET))
            },
            onJustTrack = {
                spendsViewModel.startWithPhoneCurrency()
                spendsViewModel.startTracking()
            },
            onClose = {
                coroutineScope.launch { state.hide() }
            },
        )
    }

    BottomSheetWrapper(
        name = NEW_DAY_BUDGET_DESCRIPTION_SHEET,
    ) { state ->
        NewDayBudgetDescription(
            onClose = {
                coroutineScope.launch { state.hide() }
            },
        )
    }

    BottomSheetWrapper(
        name = BUDGET_IS_OVER_DESCRIPTION_SHEET,
    ) { state ->
        BudgetIsOverDescription(
            onClose = {
                coroutineScope.launch { state.hide() }
            },
        )
    }

    if (isDebug.value) {
        BottomSheetWrapper(
            name = DEBUG_MENU_SHEET,
        ) { state ->
            DebugMenu(
                onClose = {
                    coroutineScope.launch { state.hide() }
                },
            )
        }
    }

    BottomSheetWrapper(
        name = BUG_REPORTER_SHEET,
    ) { state ->
        BugReporter(
            onClose = {
                coroutineScope.launch { state.hide() }
            },
        )
    }

    BottomSheetWrapper(
        name = SETTINGS_CHANGE_THEME_SHEET,
    ) { state ->
        ThemeSwitcherDialog(
            onClose = {
                coroutineScope.launch { state.hide() }
            }
        )
    }

    BottomSheetWrapper(
        name = SETTINGS_CHANGE_LOCALE_SHEET,
    ) { state ->
        LangSwitcherDialog(
            onClose = {
                coroutineScope.launch { state.hide() }
            }
        )
    }

    BottomSheetWrapper(
        name = SETTINGS_TRY_WIDGET_SHEET,
    ) { state ->
        TryWidgetDialog()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        Confetti(
            modifier = Modifier.fillMaxSize(),
            controller = appViewModel.confettiController,
        )
    }
}