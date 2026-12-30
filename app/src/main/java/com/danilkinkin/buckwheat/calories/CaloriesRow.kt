package com.danilkinkin.buckwheat.calories

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.di.MOST_CALORIES
import com.danilkinkin.buckwheat.di.VERY_LOW_CALORIES

@Composable
fun CaloriesRow(caloriesViewModel: CaloriesViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val target by caloriesViewModel.target.observeAsState()
    var isAsking by remember { mutableStateOf(false) }

    ButtonRow(
        icon = painterResource(R.drawable.ic_analytics),
        text = stringResource(R.string.calories),
        description = target?.let { stringResource(R.string.calories_a_day, formatCalories(context, it)) }
            ?: stringResource(R.string.calories_description),
        endContent = {
            Switch(
                modifier = Modifier.scale(0.75f),
                checked = target != null,
                onCheckedChange = { if (it) isAsking = true else caloriesViewModel.setTarget(null) },
            )
        },
        onClick = { isAsking = true },
    )

    if (isAsking) CalorieTargetDialog(
        current = target,
        onSave = {
            caloriesViewModel.setTarget(it)
            isAsking = false
        },
        onClose = { isAsking = false },
    )
}

@Composable
private fun CalorieTargetDialog(current: Int?, onSave: (Int) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf(current?.toString().orEmpty()) }
    val typed = text.toIntOrNull()
    // Nobody is told off for the first digit of 2000
    val isVeryLow = typed != null && text.length >= 3 && typed <= VERY_LOW_CALORIES

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.calories_how_many)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(5) },
                suffix = { Text(CALORIES_UNIT.value!!) },
                supportingText = {
                    Text(stringResource(if (isVeryLow) R.string.calories_very_low else R.string.calories_your_number))
                },
                isError = isVeryLow,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = {
            TextButton(
                enabled = typed != null && typed in VERY_LOW_CALORIES + 1..MOST_CALORIES,
                onClick = { onSave(typed!!) },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
        },
    )
}
