package com.danilkinkin.buckwheat.keyboard

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.calories.CaloriesViewModel
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.di.TUTORS
import com.danilkinkin.buckwheat.editor.EditMode
import com.danilkinkin.buckwheat.editor.EditStage
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.onboarding.ON_BOARDING_SHEET
import com.danilkinkin.buckwheat.quick.message
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.util.getFloatDivider
import com.danilkinkin.buckwheat.util.join
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.tryConvertStringToNumber
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.math.BigDecimal

val BUTTON_GAP = 6.dp

enum class KeyboardAction { PUT_NUMBER, SET_DOT, REMOVE_LAST }

@Composable
fun Keyboard(
    modifier: Modifier = Modifier,
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
    caloriesViewModel: CaloriesViewModel = hiltViewModel(),
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val mode by editorViewModel.mode.observeAsState(EditMode.ADD)
    val isRefund by editorViewModel.isRefund.observeAsState(false)
    val refundSaved = stringResource(R.string.refund_saved)
    val loggedTwice = stringResource(R.string.logged_twice)
    val refundTooBig = stringResource(R.string.refund_too_big)
    val undo = stringResource(R.string.remove_spent_undo)
    val finishPeriodDate by spendsViewModel.finishPeriodDate.observeAsState()
    val currentRawSpent by editorViewModel.rawSpentValue.observeAsState("")
    val addends by editorViewModel.addends.observeAsState(emptyList())
    var debugProgress by remember { mutableStateOf(0) }
    val askFirst by appViewModel.askFirst.observeAsState()
    var isAskingFirst by remember { mutableStateOf(false) }
    val dispatch = rememberAppKeyboardDispatcher { action, value ->
        var isMutate = true
        var newValue = editorViewModel.rawSpentValue.value ?: ""

        when (action) {
            KeyboardAction.PUT_NUMBER -> {
                newValue += value
            }

            KeyboardAction.SET_DOT -> {
                newValue += "."
            }

            KeyboardAction.REMOVE_LAST -> {
                newValue = newValue.dropLast(1)

                if (newValue == "" && editorViewModel.addends.value!!.isNotEmpty()) {
                    editorViewModel.rawSpentValue.value = ""
                    editorViewModel.modifyEditingSpent(BigDecimal.ZERO)
                    return@rememberAppKeyboardDispatcher
                }

                if (newValue == "") {
                    if (mode === EditMode.ADD) runBlocking {
                        editorViewModel.clearAmount()

                        isMutate = false
                    }
                }
            }
        }

        if (isMutate) runBlocking {
            editorViewModel.rawSpentValue.value =
                tryConvertStringToNumber(newValue).join(third = false)

            if (editorViewModel.stage.value === EditStage.IDLE) editorViewModel.startCreatingSpent()
            editorViewModel.modifyEditingSpent(editorViewModel.rawSpentValue.value!!.toBigDecimal())
        } else if (newValue == "") {
            editorViewModel.rawSpentValue.value = newValue
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(14.dp)
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .weight(1F)
        ) {
            for (i in 7..9) {
                KeyboardButton(
                    modifier = Modifier
                        .weight(1F)
                        .padding(BUTTON_GAP),
                    type = KeyboardButtonType.DEFAULT,
                    text = i.toString(),
                    onClick = {
                        dispatch(KeyboardAction.PUT_NUMBER, i)
                        debugProgress = 0
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                )
            }
            KeyboardButton(
                modifier = Modifier
                    .weight(1F)
                    .padding(BUTTON_GAP),
                type = KeyboardButtonType.SECONDARY,
                icon = painterResource(R.drawable.ic_backspace),
                iconDescription = stringResource(R.string.delete),
                onClick = {
                    // The amount field has nothing to delete here, so this comes before it
                    if (!editorViewModel.takeBackPlus()) dispatch(KeyboardAction.REMOVE_LAST, null)
                    debugProgress = 0
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                },
                onLongClick = {
                    debugProgress = 0
                    if (mode === EditMode.ADD) {
                        editorViewModel.clearAmount()
                    } else {
                        editorViewModel.addends.value = emptyList()
                        editorViewModel.rawSpentValue.value =
                            tryConvertStringToNumber("0").join(third = false)

                        if (editorViewModel.stage.value === EditStage.IDLE) editorViewModel.startCreatingSpent()
                        editorViewModel.modifyEditingSpent(editorViewModel.rawSpentValue.value!!.toBigDecimal())
                    }
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
            )
        }
        Row(
            Modifier
                .fillMaxSize()
                .weight(3F)
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .weight(3F)
            ) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .weight(1F)
                ) {
                    for (i in 4..6) {
                        KeyboardButton(
                            modifier = Modifier
                                .weight(1F)
                                .padding(BUTTON_GAP),
                            type = KeyboardButtonType.DEFAULT,
                            text = i.toString(),
                            onClick = {
                                dispatch(KeyboardAction.PUT_NUMBER, i)
                                debugProgress = 0
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxSize()
                        .weight(1F)
                ) {
                    for (i in 1..3) {
                        KeyboardButton(
                            modifier = Modifier
                                .weight(1F)
                                .padding(BUTTON_GAP),
                            type = KeyboardButtonType.DEFAULT,
                            text = i.toString(),
                            onClick = {
                                dispatch(KeyboardAction.PUT_NUMBER, i)
                                debugProgress = 0
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxSize()
                        .weight(1F)
                ) {
                    KeyboardButton(
                        modifier = Modifier
                            .weight(1F)
                            .padding(BUTTON_GAP),
                        type = KeyboardButtonType.DEFAULT,
                        text = "0",
                        onClick = {
                            dispatch(KeyboardAction.PUT_NUMBER, 0)
                            debugProgress += 1
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                    )
                    KeyboardButton(
                        modifier = Modifier
                            .weight(1F)
                            .padding(BUTTON_GAP),
                        type = KeyboardButtonType.DEFAULT,
                        text = getFloatDivider(),
                        onClick = {
                            dispatch(KeyboardAction.SET_DOT, null)
                            debugProgress = if (debugProgress == 8) -1 else 0
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                    KeyboardButton(
                        modifier = Modifier
                            .weight(1F)
                            .padding(BUTTON_GAP),
                        type = KeyboardButtonType.SECONDARY,
                        text = "+",
                        onClick = {
                            editorViewModel.plus()
                            debugProgress = 0
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                }
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .weight(1F)
            ) {
                val fixedSpent = tryConvertStringToNumber(currentRawSpent).join(third = false)

                AnimatedContent(
                    label = "Delete or Apply",
                    targetState = (fixedSpent == "0" || fixedSpent == "0." || fixedSpent == "0.0")
                            && mode === EditMode.EDIT && !isRefund && addends.isEmpty(),
                    transitionSpec = {
                        if (targetState && !initialState) {
                            fadeIn(
                                tween(durationMillis = 250)
                            ) togetherWith fadeOut(
                                tween(durationMillis = 250)
                            )
                        } else {
                            fadeIn(
                                tween(durationMillis = 250)
                            ) togetherWith fadeOut(
                                tween(durationMillis = 250)
                            )
                        }.using(
                            SizeTransform(clip = false)
                        )
                    }
                ) { targetIsDelete ->
                    if (targetIsDelete) {
                        KeyboardButton(
                            modifier = Modifier
                                .weight(1F)
                                .padding(BUTTON_GAP),
                            type = KeyboardButtonType.DELETE,
                            icon = painterResource(R.drawable.ic_delete_forever),
                            onClick = {
                                editorViewModel.editedTransaction?.let {
                                    spendsViewModel.removeSpent(
                                        it
                                    )
                                }
                                editorViewModel.resetEditingSpent()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        )
                    } else {
                        val save: () -> Unit = save@{
                            if (debugProgress == -1) {
                                editorViewModel.resetEditingSpent()

                                appViewModel.setIsDebug(!appViewModel.isDebug.value!!)

                                coroutineScope.launch {
                                    appViewModel.showSnackbar(
                                        "Debug ${
                                            if (appViewModel.isDebug.value!!) {
                                                "ON"
                                            } else {
                                                "OFF"
                                            }
                                        }"
                                    )
                                }

                                return@save
                            }

                            debugProgress = 0

                            if (editorViewModel.isCalories.value == true) {
                                if (!editorViewModel.canCommitEditingSpent()) return@save

                                caloriesViewModel.log(
                                    editorViewModel.currentSpent,
                                    editorViewModel.currentComment.value.orEmpty(),
                                )
                                editorViewModel.resetEditingSpent()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                return@save
                            }

                            // There's nothing to take it off. What's typed stays, for after this.
                            if (finishPeriodDate == null) {
                                appViewModel.openSheet(PathState(ON_BOARDING_SHEET))
                                return@save
                            }

                            if (isRefund) {
                                val spend = editorViewModel.editedTransaction!!
                                val amount = editorViewModel.currentSpent

                                if (!editorViewModel.canCommitEditingSpent()) return@save

                                if (amount > spend.value) {
                                    appViewModel.showSnackbar(refundTooBig)
                                    return@save
                                }

                                spendsViewModel.refundSpent(spend, amount)
                                editorViewModel.resetEditingSpent()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                appViewModel.showSnackbar(
                                    message = refundSaved,
                                    actionLabel = undo,
                                    duration = SnackbarDuration.Long,
                                ) {
                                    if (it == SnackbarResult.ActionPerformed) {
                                        spendsViewModel.undoRefund(spend, amount)
                                    }
                                }
                                return@save
                            }

                            runBlocking {
                                if (editorViewModel.canCommitEditingSpent()) {
                                    if (mode == EditMode.EDIT) {
                                        val newVersionOfSpent =
                                            editorViewModel.editedTransaction!!.copy(
                                                value = editorViewModel.currentSpent,
                                                date = editorViewModel.currentDate,
                                                comment = (editorViewModel.currentComment.value
                                                    ?: "").trim(),
                                                isSpread = editorViewModel.isSpread.value == true,
                                                note = editorViewModel.note.value.orEmpty().trim(),
                                                photo = editorViewModel.photo.value,
                                            )

                                        spendsViewModel.removeSpent(
                                            editorViewModel.editedTransaction!!,
                                            silent = true
                                        )
                                        spendsViewModel.addSpent(newVersionOfSpent)
                                    } else {
                                        // Read now, because the keypad is emptied before it's saved
                                        val spentTag = editorViewModel.currentComment.value.orEmpty().trim()

                                        spendsViewModel.logSpent(
                                            onNearLimit = {
                                                appViewModel.showSnackbar(
                                                    message = it.message(context, spentTag, spendsViewModel.currency.value!!),
                                                    duration = SnackbarDuration.Long,
                                                )
                                            },
                                            onTwice = { undoSpend ->
                                                appViewModel.showSnackbar(
                                                    message = loggedTwice,
                                                    actionLabel = undo,
                                                    duration = SnackbarDuration.Long,
                                                ) {
                                                    if (it == SnackbarResult.ActionPerformed) undoSpend()
                                                }
                                            },
                                            spend = Transaction(
                                                type = if (editorViewModel.isMoneyIn.value == true) {
                                                    TransactionType.MONEY_IN
                                                } else {
                                                    TransactionType.SPENT
                                                },
                                                value = editorViewModel.currentSpent,
                                                date = editorViewModel.dateOfNewSpend(),
                                                comment = (editorViewModel.currentComment.value
                                                    ?: "").trim(),
                                                isSpread = editorViewModel.isMoneyIn.value != true &&
                                                        editorViewModel.isSpread.value == true,
                                                note = editorViewModel.note.value.orEmpty().trim(),
                                                photo = editorViewModel.photo.value,
                                            )
                                        )
                                        appViewModel.activateTutorial(TUTORS.OPEN_HISTORY)
                                    }

                                    editorViewModel.resetEditingSpent()
                                }
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }

                        KeyboardButton(
                            modifier = Modifier
                                .weight(1F)
                                .padding(BUTTON_GAP),
                            type = KeyboardButtonType.PRIMARY,
                            icon = painterResource(R.drawable.ic_apply),
                            iconDescription = stringResource(R.string.save),
                            onClick = {
                                val limit = askFirst
                                val isNewSpend = mode == EditMode.ADD && !isRefund &&
                                        editorViewModel.isCalories.value != true && editorViewModel.isMoneyIn.value != true

                                if (limit != null && isNewSpend && debugProgress != -1 && editorViewModel.currentSpent >= limit) {
                                    isAskingFirst = true
                                } else {
                                    save()
                                }
                            }
                        )
                        if (isAskingFirst) AskFirstDialog(
                            amount = numberFormat(context, editorViewModel.currentSpent, spendsViewModel.currency.value!!).trim(),
                            onSave = {
                                isAskingFirst = false
                                save()
                            },
                            onClose = { isAskingFirst = false },
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
fun KeyboardPreview() {
    BuckwheatTheme {
        Keyboard()
    }
}
