package com.danilkinkin.buckwheat.backup

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.util.prettyDate
import java.time.LocalDate

class BackupActions(val save: () -> Unit, val restore: () -> Unit)

/** Saving to a file, and restoring from one. Asks before it replaces anything. */
@Composable
fun rememberBackupActions(
    activityResultRegistryOwner: ActivityResultRegistryOwner?,
    onRestored: () -> Unit = {},
    backupViewModel: BackupViewModel = hiltViewModel(),
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
): BackupActions {
    if (activityResultRegistryOwner === null) return BackupActions({}, {})

    val context = LocalContext.current
    val toRestore by backupViewModel.toRestore.observeAsState()

    val problem = { it: BackupProblem ->
        appViewModel.showSnackbar(
            context.getString(
                when (it) {
                    BackupProblem.FAILED -> R.string.backup_failed
                    BackupProblem.NOT_A_BACKUP -> R.string.backup_not_valid
                    BackupProblem.NEWER -> R.string.backup_newer
                }
            )
        )
    }

    fun restore(backup: Backup, canUndo: Boolean) {
        backupViewModel.restore(
            backup,
            onRestored = { before ->
                // Whatever was being edited may not exist any more
                editorViewModel.resetEditingSpent()
                spendsViewModel.onEverythingReplaced()

                appViewModel.showSnackbar(
                    message = context.getString(
                        if (canUndo) R.string.backup_restored else R.string.backup_undone
                    ),
                    actionLabel = if (canUndo) context.getString(R.string.remove_spent_undo) else null,
                    duration = if (canUndo) SnackbarDuration.Long else SnackbarDuration.Short,
                ) {
                    if (it == SnackbarResult.ActionPerformed) restore(before, canUndo = false)
                }

                if (canUndo) onRestored()
            },
            onProblem = problem,
        )
    }

    val actions = CompositionLocalProviderWithResult(activityResultRegistryOwner) {
        val saver = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")
        ) { uri ->
            if (uri !== null) backupViewModel.save(
                uri,
                onSaved = { appViewModel.showSnackbar(context.getString(R.string.backup_saved)) },
                onProblem = problem,
            )
        }
        val opener = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri !== null) backupViewModel.load(uri, onProblem = problem)
        }

        BackupActions(
            save = {
                runCatching { saver.launch("mabele-backup-${LocalDate.now()}.json") }
                    .onFailure { problem(BackupProblem.FAILED) }
            },
            // Any type, because file apps disagree on what a .json file is. The content is checked.
            restore = {
                runCatching { opener.launch(arrayOf("*/*")) }
                    .onFailure { problem(BackupProblem.FAILED) }
            },
        )
    }

    toRestore?.let { backup ->
        AlertDialog(
            onDismissRequest = { backupViewModel.toRestore.value = null },
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.restore_confirm_description,
                        backup.spendsCount,
                        prettyDate(backup.savedAt, pattern = "d MMM yyyy", simplifyIfToday = false),
                        backup.spendsCount,
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { restore(backup, canUndo = true) }) {
                    Text(stringResource(R.string.restore_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { backupViewModel.toRestore.value = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    return actions
}

/** Sheets don't have the activity's launcher by themselves, so it's handed over. */
@Composable
private fun <T> CompositionLocalProviderWithResult(
    owner: ActivityResultRegistryOwner,
    content: @Composable () -> T,
): T {
    var result: T? = null

    CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
        result = content()
    }

    return result!!
}

@Composable
fun BackupRows(activityResultRegistryOwner: ActivityResultRegistryOwner?) {
    val backup = rememberBackupActions(activityResultRegistryOwner)

    Column {
        ButtonRow(
            icon = painterResource(R.drawable.ic_file_download),
            text = stringResource(R.string.back_up),
            description = stringResource(R.string.back_up_description),
            onClick = backup.save,
        )
        ButtonRow(
            icon = painterResource(R.drawable.ic_autorenew),
            text = stringResource(R.string.restore_backup),
            onClick = backup.restore,
        )
    }
}
