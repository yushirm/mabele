package com.danilkinkin.buckwheat.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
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
import com.danilkinkin.buckwheat.base.WithResultsFrom
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.util.prettyDate
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val READ_AND_WRITE =
    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

@HiltViewModel
class AutoBackupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val autoBackup: AutoBackup,
) : ViewModel() {
    val state = settingsRepository.getAutoBackup().asLiveData()

    /** Saves one right away. A folder that doesn't work isn't kept. */
    fun turnOn(folder: Uri, onDone: (worked: Boolean) -> Unit) {
        viewModelScope.launch {
            // Without this, Android forgets the folder when the phone restarts
            val isAllowed = runCatching {
                context.contentResolver.takePersistableUriPermission(folder, READ_AND_WRITE)
            }.isSuccess

            if (isAllowed) settingsRepository.setAutoBackupFolder(folder)

            val worked = isAllowed && autoBackup.run()
            if (isAllowed && !worked) forget()
            onDone(worked)
        }
    }

    fun turnOff() {
        viewModelScope.launch { forget() }
    }

    private suspend fun forget() {
        val folder = settingsRepository.getAutoBackup().first()?.folder ?: return

        settingsRepository.setAutoBackupFolder(null)
        runCatching { context.contentResolver.releasePersistableUriPermission(folder, READ_AND_WRITE) }
    }
}

@Composable
fun AutoBackupRow(
    activityResultRegistryOwner: ActivityResultRegistryOwner?,
    autoBackupViewModel: AutoBackupViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    if (activityResultRegistryOwner === null) return

    val context = LocalContext.current
    val state by autoBackupViewModel.state.observeAsState()

    fun say(worked: Boolean) = appViewModel.showSnackbar(
        context.getString(if (worked) R.string.auto_backup_on else R.string.backup_failed)
    )

    val picker = WithResultsFrom(activityResultRegistryOwner) {
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
            if (folder !== null) autoBackupViewModel.turnOn(folder, ::say)
        }
    }

    fun pick() {
        runCatching { picker.launch(null) }.onFailure { say(worked = false) }
    }

    ButtonRow(
        icon = painterResource(R.drawable.ic_file_download),
        text = stringResource(R.string.auto_backup),
        description = state.let {
            when {
                it == null -> stringResource(R.string.auto_backup_description)
                it.isFailing -> stringResource(R.string.auto_backup_failing)
                it.lastSaved == null -> stringResource(R.string.auto_backup_nothing_yet)
                else -> stringResource(
                    R.string.auto_backup_last,
                    prettyDate(it.lastSaved, forceShowDate = true, human = true),
                )
            }
        },
        endContent = {
            Switch(
                modifier = Modifier.scale(0.75f),
                checked = state != null,
                onCheckedChange = { if (it) pick() else autoBackupViewModel.turnOff() },
            )
        },
        onClick = ::pick,
    )
}

/** Says so when the app opens. A backup that stopped working in silence is worse than none. */
@Composable
fun AutoBackupWarning(
    appViewModel: AppViewModel,
    autoBackupViewModel: AutoBackupViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by autoBackupViewModel.state.observeAsState()
    val isFailing = state?.isFailing == true

    LaunchedEffect(isFailing) {
        if (isFailing) appViewModel.showSnackbar(
            message = context.getString(R.string.auto_backup_failing_warning),
            duration = SnackbarDuration.Long,
        )
    }
}
