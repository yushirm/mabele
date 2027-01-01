package com.danilkinkin.buckwheat.history

import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DismissDirection
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewmodel.compose.viewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.TUTORIAL_STAGE
import com.danilkinkin.buckwheat.di.TUTORS
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.analytics.WholeBudgetCard
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.ui.colorEditor
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.util.isSameDay
import com.danilkinkin.buckwheat.util.observeLiveData
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.util.*
import kotlin.math.abs
import kotlin.math.absoluteValue

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun History(
    modifier: Modifier = Modifier,
    spendsViewModel: SpendsViewModel = viewModel(),
    appViewModel: AppViewModel = viewModel(),
    editorViewModel: EditorViewModel = viewModel(),
    pastBudget: PastBudget? = null,
    readOnly: Boolean = pastBudget != null,
    onClose: () -> Unit = {}
) {
    val scrollState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var historyList by remember { mutableStateOf<List<RowEntity>>(emptyList()) }
    val budget = spendsViewModel.budget.observeAsState(initial = BigDecimal.ZERO)
    val topUps by spendsViewModel.topUps.observeAsState(emptyList())
    val currentCurrency = spendsViewModel.currency.observeAsState(initial = ExtendCurrency.none())
    val currency = pastBudget?.currency ?: currentCurrency.value
    val entries = remember(pastBudget) {
        pastBudget?.let { MutableLiveData(it.history) } ?: spendsViewModel.history
    }
    val startPeriodDate = spendsViewModel.startPeriodDate.observeAsState(initial = Date())
    val finishPeriodDate = spendsViewModel.finishPeriodDate.observeAsState(initial = Date())
    val scrollToBottom = remember { mutableStateOf(true) }
    // Null until it's known, so the demo doesn't start for someone who has swiped already
    val tutorial by remember { appViewModel.getTutorialStage(TUTORS.SWIPE_EDIT_SPENT) }.observeAsState()
    var isUserTrySwipe by remember { mutableStateOf(false) }

    observeLiveData(entries) { transactions ->
        val composedList = emptyList<RowEntity>().toMutableList()
        var lastSpentDate: LocalDate? = null
        // Stays null on a day with only money in, because that has no spending to add up
        var lastDayTotal: BigDecimal? = null

        transactions
            .forEach { spent ->
                if (lastSpentDate === null || !isSameDay(
                        spent.date.time,
                        lastSpentDate!!.toDate().time
                    )
                ) {
                    if (lastDayTotal !== null) {
                        composedList.add(
                            RowEntity(
                                type = RowEntityType.DayTotal,
                                key = "total-${lastSpentDate}",
                                contentHash = "total-${lastSpentDate}-${lastDayTotal}",
                                transaction = null,
                                day = lastSpentDate!!,
                                dayTotal = lastDayTotal,
                            )
                        )
                    }

                    lastSpentDate = spent.date.toLocalDate()
                    lastDayTotal = null

                    composedList.add(
                        RowEntity(
                            type = RowEntityType.DayDivider,
                            key = "header-${lastSpentDate}",
                            contentHash = "header-${lastSpentDate}",
                            transaction = null,
                            day = lastSpentDate!!,
                            dayTotal = null,
                        )
                    )
                }

                if (spent.type == TransactionType.SPENT) {
                    lastDayTotal = (lastDayTotal ?: BigDecimal.ZERO) + spent.value
                }

                composedList.add(
                    RowEntity(
                        type = RowEntityType.Spent,
                        key = "spent-${spent.uid}",
                        contentHash = "spent-${spent.uid}-${spent.value}-${spent.refunded}",
                        transaction = spent,
                        day = lastSpentDate!!,
                        dayTotal = null,
                    )
                )
            }

        if (lastDayTotal !== null) {
            composedList.add(
                RowEntity(
                    type = RowEntityType.DayTotal,
                    key = "total-${lastSpentDate!!}",
                    contentHash = "total-${lastSpentDate}-${lastDayTotal}",
                    transaction = null,
                    day = lastSpentDate!!,
                    dayTotal = lastDayTotal,
                )
            )
        }

        historyList = composedList.toList().reversed().map { it }
    }

    DisposableEffect(Unit) {
        appViewModel.lockSwipeable.value = false
        scrollToBottom.value = true

        onDispose {
            appViewModel.lockSwipeable.value = false
        }
    }

    val fapScale by animateFloatAsState(
        targetValue = if (appViewModel.lockSwipeable.value) 1f else 0f,
        animationSpec = TweenSpec(250),
    )

    val animatedList = updateAnimatedItemsState(newList = historyList)
    // The newest comes first
    val newestSpend = historyList.find { it.type == RowEntityType.Spent }?.key

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                reverseLayout = true,
                state = scrollState
            ) {

                // Fixer, because if scroll fast end-checker dispose
                item("spacer-2") {
                    Spacer(modifier = Modifier.height(2.dp))
                }

                item("end-checker") {
                    DisposableEffect(Unit) {
                        appViewModel.lockSwipeable.value = false

                        onDispose {
                            appViewModel.lockSwipeable.value = true
                        }
                    }
                }

                item("spacer") {
                    Spacer(modifier = Modifier.height(18.dp))
                }

                animatedItemsIndexed(
                    state = animatedList.value,
                    key = { rowItem -> rowItem.key },
                ) { _, row ->
                    when (row.type) {
                        RowEntityType.DayDivider -> HistoryDateDivider(row.day)
                        RowEntityType.DayTotal -> TotalPerDay(
                            spentPerDay = row.dayTotal!!,
                            currency = currency,
                        )
                        RowEntityType.Spent -> if (!readOnly) {
                            // The keypad can't type a negative amount, so this one can only be removed
                            val canEdit = row.transaction!!.value.signum() >= 0
                            val edit = {
                                editorViewModel.startEditingSpent(row.transaction)
                                onClose()
                            }
                            val remove = { spendsViewModel.removeSpent(row.transaction) }
                            val editLabel = stringResource(R.string.edit)
                            val removeLabel = stringResource(R.string.delete)

                            SwipeActions(
                                startActionsConfig = SwipeActionsConfig(
                                    threshold = 0.4f,
                                    background = MaterialTheme.colorScheme.tertiaryContainer,
                                    backgroundActive = MaterialTheme.colorScheme.tertiary,
                                    iconTint = MaterialTheme.colorScheme.onTertiary,
                                    icon = painterResource(R.drawable.ic_edit),
                                    stayDismissed = false,
                                    onDismiss = { if (canEdit) edit() },
                                ),
                                endActionsConfig = SwipeActionsConfig(
                                    threshold = 0.4f,
                                    background = MaterialTheme.colorScheme.errorContainer,
                                    backgroundActive = MaterialTheme.colorScheme.error,
                                    iconTint = MaterialTheme.colorScheme.onError,
                                    icon = painterResource(R.drawable.ic_delete_forever),
                                    stayDismissed = true,
                                    onDismiss = remove,
                                ),
                                onTried = {
                                    // Straight away, because the app may be closed from here
                                    if (!isUserTrySwipe) appViewModel.passTutorial(TUTORS.SWIPE_EDIT_SPENT)
                                    isUserTrySwipe = true
                                },
                                showDemo = row.key == newestSpend && !isUserTrySwipe &&
                                        tutorial != null && tutorial != TUTORIAL_STAGE.PASSED,
                            ) { state ->
                                val size = with(LocalDensity.current) {
                                    java.lang.Float.max(
                                        java.lang.Float.min(
                                            16.dp.toPx(),
                                            abs(state.offset.value)
                                        ), 0f
                                    ).toDp()
                                }

                                val animateCorners by remember {
                                    derivedStateOf {
                                        state.offset.value.absoluteValue > 30
                                    }
                                }
                                val startCorners by animateDpAsState(
                                    targetValue = when {
                                        state.dismissDirection == DismissDirection.StartToEnd &&
                                                animateCorners -> 8.dp
                                        else -> 0.dp
                                    }
                                )
                                val endCorners by animateDpAsState(
                                    targetValue = when {
                                        state.dismissDirection == DismissDirection.EndToStart &&
                                                animateCorners -> 8.dp
                                        else -> 0.dp
                                    }
                                )

                                Box(
                                    modifier = Modifier.height(IntrinsicSize.Min)
                                ) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(
                                                vertical = min(
                                                    size / 4f,
                                                    4.dp
                                                )
                                            )
                                            .clip(RoundedCornerShape(size)),
                                        color = colorEditor,
                                        shape = RoundedCornerShape(
                                            topStart = startCorners,
                                            bottomStart = startCorners,
                                            topEnd = endCorners,
                                            bottomEnd = endCorners,
                                        ),
                                    ) {
                                    }
                                    Box(
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    ) {
                                        SpentItem(
                                            transaction = row.transaction,
                                            currency = currency,
                                            // A screen reader uses swipes for itself
                                            modifier = Modifier.semantics(mergeDescendants = true) {
                                                customActions = listOfNotNull(
                                                    if (canEdit) CustomAccessibilityAction(editLabel) { edit(); true } else null,
                                                    CustomAccessibilityAction(removeLabel) { remove(); true },
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        } else {
                            SpentItem(
                                transaction = row.transaction!!,
                                currency = currency
                            )
                        }
                    }
                }

                if (!readOnly) {
                    item("budget-info") {
                        WholeBudgetCard(
                            modifier = Modifier.padding(top = 16.dp, start = 16.dp, end = 16.dp),
                            budget = budget.value,
                            currency = currency,
                            startDate = startPeriodDate.value,
                            finishDate = finishPeriodDate.value,
                            topUps = topUps,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            ),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(
                                    LocalWindowInsets.current.calculateTopPadding()
                                )
                        )
                    }
                }
            }

            if (historyList.isEmpty()) {
                NoSpends(Modifier.weight(1f))
            }
        }

        if (!readOnly) {
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                FloatingActionButton(
                    modifier = Modifier
                        .padding(end = 24.dp, bottom = 32.dp)
                        .scale(fapScale),
                    onClick = {
                        coroutineScope.launch {
                            scrollState.animateScrollToItem(0)
                        }
                    },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_down),
                        contentDescription = stringResource(R.string.go_to_newest),
                        modifier = Modifier.size(ButtonDefaults.IconSize)
                    )

                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewDefault() {
    BuckwheatTheme {
        History()
    }
}
