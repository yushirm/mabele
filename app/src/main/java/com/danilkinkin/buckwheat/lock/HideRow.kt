package com.danilkinkin.buckwheat.lock

import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.widget.extend.ExtendWidgetReceiver

/** What the widget and the tile show instead of an amount. */
const val HIDDEN_AMOUNT = "•••"

/** No amounts where someone else can see them without opening the app. */
@Composable
fun HideRow(appViewModel: AppViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val isOn by appViewModel.isHidingAmounts.observeAsState(false)

    fun switch(on: Boolean) = appViewModel.setHidingAmounts(on) {
        // It doesn't look at the settings by itself
        ExtendWidgetReceiver.requestUpdateData(context)
    }

    ButtonRow(
        icon = painterResource(R.drawable.ic_do_not_disturb),
        text = stringResource(R.string.hide_amounts),
        description = stringResource(R.string.hide_amounts_description),
        endContent = {
            Switch(modifier = Modifier.scale(0.75f), checked = isOn, onCheckedChange = ::switch)
        },
        onClick = { switch(!isOn) },
    )
}
