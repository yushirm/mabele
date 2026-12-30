package com.danilkinkin.buckwheat.reminder

import android.Manifest
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Switch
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
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.WithResultsFrom
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.editor.dateTimeEdit.TimePickerDialog
import com.danilkinkin.buckwheat.util.toDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

private val EVENING = LocalTime.of(20, 0)

@HiltViewModel
class ReminderViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val reminder: Reminder,
) : ViewModel() {
    val time = settingsRepository.getReminderTime().asLiveData()

    fun set(time: LocalTime?) {
        viewModelScope.launch {
            settingsRepository.setReminderTime(time)
            reminder.schedule()
        }
    }
}

@Composable
fun ReminderRow(
    activityResultRegistryOwner: ActivityResultRegistryOwner?,
    reminderViewModel: ReminderViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    if (activityResultRegistryOwner === null) return

    val context = LocalContext.current
    val time by reminderViewModel.time.observeAsState()
    var isPicking by remember { mutableStateOf(false) }

    fun turnOn() {
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            reminderViewModel.set(EVENING)
        } else {
            appViewModel.showSnackbar(context.getString(R.string.reminder_not_allowed))
        }
    }

    val permission = WithResultsFrom(activityResultRegistryOwner) {
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { turnOn() }
    }

    fun switch(isOn: Boolean) = when {
        !isOn -> reminderViewModel.set(null)
        // Older phones allow notifications from the start
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else -> turnOn()
    }

    ButtonRow(
        icon = painterResource(R.drawable.ic_clock),
        text = stringResource(R.string.reminder),
        description = stringResource(R.string.reminder_description),
        endCaption = time?.let {
            DateFormat.getTimeFormat(context).format(LocalDate.now().atTime(it).toDate())
        },
        endContent = {
            Switch(
                modifier = Modifier.scale(0.75f),
                checked = time != null,
                onCheckedChange = ::switch,
            )
        },
        onClick = { if (time == null) switch(true) else isPicking = true },
    )

    if (isPicking) {
        TimePickerDialog(
            initTime = time ?: EVENING,
            onSelect = { hour, minute, _ ->
                reminderViewModel.set(LocalTime.of(hour, minute))
                isPicking = false
            },
            onClose = { isPicking = false },
        )
    }
}
