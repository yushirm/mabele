package com.danilkinkin.buckwheat.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.CheckedRow
import com.danilkinkin.buckwheat.util.DayClock
import com.danilkinkin.buckwheat.util.LATEST_DAY_END
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import java.time.LocalDate

/** A midnight snack can count for the evening before. */
@Composable
fun DayEndRow() {
    val context = LocalContext.current
    var hours by remember { mutableStateOf(DayClock.dayEnd.hours) }
    var isPicking by remember { mutableStateOf(false) }

    @Composable
    fun name(hours: Int) = if (hours == 0) stringResource(R.string.day_end_midnight) else
        prettyDate(LocalDate.now().atTime(hours, 0).toDate(), forceHideDate = true)

    ButtonRow(
        icon = painterResource(R.drawable.ic_dark_mode),
        text = stringResource(R.string.day_end),
        description = stringResource(R.string.day_end_description),
        endCaption = name(hours),
        onClick = { isPicking = true },
    )

    if (isPicking) AlertDialog(
        onDismissRequest = { isPicking = false },
        title = { Text(stringResource(R.string.day_end)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                (0..LATEST_DAY_END).forEach {
                    CheckedRow(
                        checked = it == hours,
                        onValueChange = { _ ->
                            DayClock.set(context, it)
                            hours = it
                            isPicking = false
                        },
                        text = name(it),
                    )
                }
                Text(stringResource(R.string.day_end_hint), Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = { isPicking = false }) { Text(stringResource(R.string.cancel)) }
        },
    )
}
