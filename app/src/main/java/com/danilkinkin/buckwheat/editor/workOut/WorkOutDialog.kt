package com.danilkinkin.buckwheat.editor.workOut

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.util.numberFormat
import java.math.BigDecimal

private val TIPS = listOf(0, 10, 12, 15)

/** Exchange rates have more decimals than money. */
private val RATE = Regex("""\d{0,6}([.,]\d{0,6})?""")

fun readRate(text: String): BigDecimal? =
    text.replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() > 0 }

/** Splits what's typed, adds a tip or changes it into your currency. The result goes back on the keypad. */
@Composable
fun WorkOutDialog(
    amount: BigDecimal,
    currency: ExtendCurrency,
    /** The one used before, because a trip has more than one dinner. It's only used once it's switched on. */
    lastRate: String,
    onDone: (share: BigDecimal, rate: String?) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var people by rememberSaveable { mutableIntStateOf(1) }
    var tip by rememberSaveable { mutableIntStateOf(0) }
    var isForeign by rememberSaveable { mutableStateOf(false) }
    var rateText by rememberSaveable { mutableStateOf(lastRate) }
    val rate = readRate(rateText)
    val share = if (isForeign && rate == null) null else {
        workOut(amount, rate.takeIf { isForeign }, tip, people).takeIf { it.signum() > 0 }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(
                share?.let { stringResource(R.string.work_out_share, numberFormat(context, it, currency).trim()) }
                    ?: stringResource(R.string.work_out)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = pluralStringResource(R.plurals.work_out_people, people, people),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    val fewer = stringResource(R.string.work_out_fewer)
                    val more = stringResource(R.string.work_out_more)
                    OutlinedIconButton(
                        enabled = people > 1,
                        onClick = { people-- },
                        modifier = Modifier.semantics { contentDescription = fewer },
                    ) { Text("−") }
                    OutlinedIconButton(
                        enabled = people < MOST_PEOPLE,
                        onClick = { people++ },
                        modifier = Modifier.semantics { contentDescription = more },
                    ) { Text("+") }
                }
                Text(stringResource(R.string.work_out_tip), style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TIPS.forEach {
                        FilterChip(
                            selected = tip == it,
                            onClick = { tip = it },
                            label = { Text("$it%") },
                        )
                    }
                }
                FilterChip(
                    selected = isForeign,
                    onClick = { isForeign = !isForeign },
                    label = { Text(stringResource(R.string.work_out_foreign)) },
                )
                if (isForeign) OutlinedTextField(
                    value = rateText,
                    onValueChange = { if (RATE.matches(it)) rateText = it },
                    label = { Text(stringResource(R.string.work_out_rate)) },
                    supportingText = { Text(stringResource(R.string.work_out_rate_hint)) },
                    suffix = { currency.value?.let { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = share != null,
                onClick = { onDone(share!!, rateText.takeIf { isForeign }) },
            ) { Text(stringResource(R.string.work_out_use)) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
        },
    )
}
