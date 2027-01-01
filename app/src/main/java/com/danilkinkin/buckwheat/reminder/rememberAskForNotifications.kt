package com.danilkinkin.buckwheat.reminder

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.WithResultsFrom
import com.danilkinkin.buckwheat.data.AppViewModel

/** Asks Android's question if it has to, and then does [onAllowed]. Says so when notifications are off. */
@Composable
fun rememberAskForNotifications(
    activityResultRegistryOwner: ActivityResultRegistryOwner,
    appViewModel: AppViewModel,
    onAllowed: () -> Unit,
): () -> Unit {
    val context = LocalContext.current

    fun goOn() {
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            onAllowed()
        } else {
            appViewModel.showSnackbar(context.getString(R.string.reminder_not_allowed))
        }
    }

    val permission = WithResultsFrom(activityResultRegistryOwner) {
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { goOn() }
    }

    return {
        // Older phones allow notifications from the start
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            goOn()
        }
    }
}
