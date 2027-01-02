package com.danilkinkin.buckwheat.settings

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.BuildConfig
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.ai.AiRow
import com.danilkinkin.buckwheat.backup.AutoBackupRow
import com.danilkinkin.buckwheat.backup.BackupRows
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.calories.CaloriesRow
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.keyboard.AskFirstRow
import com.danilkinkin.buckwheat.lock.HideRow
import com.danilkinkin.buckwheat.lock.LockRow
import com.danilkinkin.buckwheat.quick.QUICK_SHEET
import com.danilkinkin.buckwheat.reminder.BudgetEndRow
import com.danilkinkin.buckwheat.reminder.RecapRow
import com.danilkinkin.buckwheat.reminder.ReminderRow
import com.danilkinkin.buckwheat.ui.BuckwheatTheme
import com.danilkinkin.buckwheat.wallet.ExportEverythingRow
import com.danilkinkin.buckwheat.whatsnew.WHATS_NEW_SHEET

const val SETTINGS_SHEET = "settings"

@Composable
fun Settings(
    activityResultRegistryOwner: ActivityResultRegistryOwner? = null,
    onTriedWidget: () -> Unit = {},
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val localBottomSheetScrollState = LocalBottomSheetScrollState.current

    val navigationBarHeight = androidx.compose.ui.unit.max(
        LocalWindowInsets.current.calculateBottomPadding(),
        16.dp,
    )

    Surface(Modifier.padding(top = localBottomSheetScrollState.topPadding)) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = navigationBarHeight)
            ) {
                ThemeSwitcher()
                LangSwitcher()
                TryWidget(onTried = {
                    onTriedWidget()
                })
                ReminderRow(activityResultRegistryOwner)
                RecapRow(activityResultRegistryOwner)
                BudgetEndRow(activityResultRegistryOwner)
                DayEndRow()
                LockRow()
                HideRow()
                ButtonRow(
                    icon = painterResource(R.drawable.ic_keyboard),
                    text = stringResource(R.string.quick),
                    description = stringResource(R.string.quick_description),
                    onClick = { appViewModel.openSheet(PathState(QUICK_SHEET)) },
                )
                AskFirstRow()
                CaloriesRow()
                AiRow()
                ExportEverythingRow(activityResultRegistryOwner)
                BackupRows(activityResultRegistryOwner)
                AutoBackupRow(activityResultRegistryOwner)
                ButtonRow(
                    text = stringResource(R.string.version, BuildConfig.VERSION_NAME),
                    description = stringResource(R.string.whats_new),
                    onClick = { appViewModel.openSheet(PathState(WHATS_NEW_SHEET)) },
                )
                About(Modifier.padding(start = 16.dp, end = 16.dp))
            }
        }
    }
}

@Preview(name = "Default")
@Composable
private fun PreviewDefault() {
    BuckwheatTheme {
        Settings()
    }
}

@Preview(name = "Night mode", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PreviewNightMode() {
    BuckwheatTheme {
        Settings()
    }
}
