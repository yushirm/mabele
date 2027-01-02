package com.danilkinkin.buckwheat.reminder

import android.text.format.DateFormat
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.editor.dateTimeEdit.TimePickerDialog
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.toDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject

private val EVENING = LocalTime.of(20, 0)

@HiltViewModel
class ReminderViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val reminder: Reminder,
) : ViewModel() {
    val time = settingsRepository.getReminderTime().asLiveData()

    val isRecapOn = settingsRepository.isWeekRecapOn().asLiveData()

    val isBillReminderOn = settingsRepository.isBillReminderOn().asLiveData()

    val isBudgetEndOn = settingsRepository.isBudgetEndOn().asLiveData()

    fun setBudgetEnd(on: Boolean) {
        viewModelScope.launch {
            settingsRepository.setBudgetEnd(on)
            reminder.schedule()
        }
    }

    fun setBillReminder(on: Boolean) {
        viewModelScope.launch {
            settingsRepository.setBillReminder(on)
            reminder.schedule()
        }
    }

    fun setRecap(on: Boolean) {
        viewModelScope.launch {
            settingsRepository.setWeekRecap(on)
            reminder.schedule()
        }
    }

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

    val turnOn = rememberAskForNotifications(activityResultRegistryOwner, appViewModel) {
        reminderViewModel.set(EVENING)
    }

    fun switch(isOn: Boolean) = if (isOn) turnOn() else reminderViewModel.set(null)

    ButtonRow(
        icon = painterResource(R.drawable.ic_clock),
        text = stringResource(R.string.reminder),
        description = stringResource(R.string.reminder_description),
        endCaption = time?.let {
            DateFormat.getTimeFormat(context).format(dayNow().atTime(it).toDate())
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

/** A look back at the week, on Monday morning. */
@Composable
fun RecapRow(
    activityResultRegistryOwner: ActivityResultRegistryOwner?,
    reminderViewModel: ReminderViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    if (activityResultRegistryOwner === null) return

    val isOn by reminderViewModel.isRecapOn.observeAsState(false)

    NotificationRow(
        activityResultRegistryOwner = activityResultRegistryOwner,
        appViewModel = appViewModel,
        icon = R.drawable.ic_calendar,
        text = R.string.recap,
        description = R.string.recap_description,
        isOn = isOn,
        onSwitch = reminderViewModel::setRecap,
    )
}

/** How a budget went, the morning after its last day. */
@Composable
fun BudgetEndRow(
    activityResultRegistryOwner: ActivityResultRegistryOwner?,
    reminderViewModel: ReminderViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    if (activityResultRegistryOwner === null) return

    val isOn by reminderViewModel.isBudgetEndOn.observeAsState(false)

    NotificationRow(
        activityResultRegistryOwner = activityResultRegistryOwner,
        appViewModel = appViewModel,
        icon = R.drawable.ic_balance_wallet,
        text = R.string.budget_over,
        description = R.string.budget_over_description,
        isOn = isOn,
        onSwitch = reminderViewModel::setBudgetEnd,
    )
}

/** Says it the evening before a bill goes off. */
@Composable
fun BillReminderRow(
    activityResultRegistryOwner: ActivityResultRegistryOwner?,
    reminderViewModel: ReminderViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    if (activityResultRegistryOwner === null) return

    val isOn by reminderViewModel.isBillReminderOn.observeAsState(false)

    NotificationRow(
        activityResultRegistryOwner = activityResultRegistryOwner,
        appViewModel = appViewModel,
        icon = R.drawable.ic_clock,
        text = R.string.bill_reminder,
        description = R.string.bill_reminder_description,
        isOn = isOn,
        onSwitch = reminderViewModel::setBillReminder,
    )
}

/** Turning it on asks for the permission first. */
@Composable
private fun NotificationRow(
    activityResultRegistryOwner: ActivityResultRegistryOwner,
    appViewModel: AppViewModel,
    @DrawableRes icon: Int,
    @StringRes text: Int,
    @StringRes description: Int,
    isOn: Boolean,
    onSwitch: (Boolean) -> Unit,
) {
    val turnOn = rememberAskForNotifications(activityResultRegistryOwner, appViewModel) { onSwitch(true) }

    fun switch(on: Boolean) = if (on) turnOn() else onSwitch(false)

    ButtonRow(
        icon = painterResource(icon),
        text = stringResource(text),
        description = stringResource(description),
        endContent = {
            Switch(
                modifier = Modifier.scale(0.75f),
                checked = isOn,
                onCheckedChange = ::switch,
            )
        },
        onClick = { switch(!isOn) },
    )
}
