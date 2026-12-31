package com.danilkinkin.buckwheat.lock

import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.data.AppViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LockViewModel @Inject constructor(val lock: AppLock) : ViewModel() {
    fun turn(on: Boolean) {
        viewModelScope.launch { lock.turn(on) }
    }
}

@Composable
fun LockRow(
    lockViewModel: LockViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lock = lockViewModel.lock

    // Asked both ways: on, to be sure it works, and off, so nobody else can take it off
    fun switch() {
        if (!lock.canLock()) {
            if (lock.isOn) lockViewModel.turn(false)
            else appViewModel.showSnackbar(context.getString(R.string.lock_needs_pin))
        } else {
            askForFingerprint(context, context.getString(R.string.unlock_title)) { lockViewModel.turn(!lock.isOn) }
        }
    }

    ButtonRow(
        icon = painterResource(R.drawable.ic_lock),
        text = stringResource(R.string.lock),
        description = stringResource(R.string.lock_description),
        endContent = {
            Switch(modifier = Modifier.scale(0.75f), checked = lock.isOn, onCheckedChange = { switch() })
        },
        onClick = { switch() },
    )
}
