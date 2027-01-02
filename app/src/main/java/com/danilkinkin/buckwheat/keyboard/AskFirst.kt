package com.danilkinkin.buckwheat.keyboard

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.history.readLimit
import com.danilkinkin.buckwheat.util.numberFormat

/** A moment to think, for whoever asked for one. */
@Composable
fun AskFirstDialog(amount: String, onSave: () -> Unit, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.ask_first_title, amount)) },
    text = { Text(stringResource(R.string.ask_first_text)) },
    confirmButton = { TextButton(onClick = onSave) { Text(stringResource(R.string.ask_first_log)) } },
    dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.ask_first_not)) } },
)

@Composable
fun AskFirstRow(
    appViewModel: AppViewModel = hiltViewModel(),
    spendsViewModel: SpendsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val limit by appViewModel.askFirst.observeAsState()
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    var isTyping by rememberSaveable { mutableStateOf(false) }

    ButtonRow(
        icon = painterResource(R.drawable.ic_priority_high),
        text = stringResource(R.string.ask_first),
        description = stringResource(R.string.ask_first_description),
        endCaption = limit?.let { numberFormat(context, it, currency).trim() },
        onClick = { isTyping = true },
    )

    if (isTyping) {
        var text by rememberSaveable { mutableStateOf(limit?.stripTrailingZeros()?.toPlainString().orEmpty()) }

        AlertDialog(
            onDismissRequest = { isTyping = false },
            title = { Text(stringResource(R.string.ask_first)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (AMOUNT.matches(it)) text = it },
                    label = { Text(stringResource(R.string.ask_first_from)) },
                    supportingText = { Text(stringResource(R.string.ask_first_hint)) },
                    suffix = { currency.value?.let { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            },
            confirmButton = {
                TextButton(
                    // Empty turns it off
                    enabled = readLimit(text) != null || (text.isEmpty() && limit != null),
                    onClick = {
                        appViewModel.setAskFirst(readLimit(text))
                        isTyping = false
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { isTyping = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
