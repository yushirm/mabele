package com.danilkinkin.buckwheat.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.TYPING_DIALOG
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.taglook.TagLook
import com.danilkinkin.buckwheat.taglook.TagLookFields
import java.math.BigDecimal

/** At most two decimals, with a dot or a comma. */
val AMOUNT = Regex("""\d{0,9}([.,]\d{0,2})?""")

/** Null when it's empty or nothing. */
fun readLimit(text: String): BigDecimal? =
    text.replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.setScale(2)

@Composable
fun EditTagDialog(
    tag: String,
    limit: BigDecimal?,
    weekLimit: BigDecimal?,
    currency: ExtendCurrency,
    otherTags: List<String>,
    look: TagLook,
    onSave: (name: String, limit: BigDecimal?, weekLimit: BigDecimal?, look: TagLook) -> Unit,
    onClose: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(tag) }
    var limitText by rememberSaveable { mutableStateOf(limit?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    var weekText by rememberSaveable { mutableStateOf(weekLimit?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    var newLook by remember { mutableStateOf(look) }
    // Joining takes the other tag's spelling, or there would be Food and food
    val other = otherTags.find { it.equals(name.trim(), ignoreCase = true) }

    AlertDialog(
        modifier = Modifier.imePadding(),
        properties = TYPING_DIALOG,
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.edit_tag)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.tag_name)) },
                    supportingText = {
                        Text(other?.let { stringResource(R.string.rename_tag_joins, it) }
                            ?: stringResource(R.string.rename_tag_hint))
                    },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { if (AMOUNT.matches(it)) limitText = it },
                    label = { Text(stringResource(R.string.tag_limit)) },
                    supportingText = { Text(stringResource(R.string.tag_limit_hint)) },
                    suffix = { currency.value?.let { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = weekText,
                    onValueChange = { if (AMOUNT.matches(it)) weekText = it },
                    label = { Text(stringResource(R.string.tag_limit_week)) },
                    supportingText = { Text(stringResource(R.string.tag_limit_week_hint)) },
                    suffix = { currency.value?.let { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                TagLookFields(newLook) { newLook = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && (name.trim() != tag ||
                        readLimit(limitText) != limit || readLimit(weekText) != weekLimit || newLook != look),
                onClick = { onSave(other ?: name.trim(), readLimit(limitText), readLimit(weekText), newLook) },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
        },
    )
}
