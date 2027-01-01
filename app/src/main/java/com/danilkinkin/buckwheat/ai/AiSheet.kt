package com.danilkinkin.buckwheat.ai

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PersistableBundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.MainActivity
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.base.WithResultsFrom
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.SpendsViewModel

const val AI_SHEET = "ai"

@Composable
fun AiRow(appViewModel: AppViewModel = hiltViewModel()) {
    ButtonRow(
        icon = painterResource(R.drawable.ic_ai),
        text = stringResource(R.string.ai),
        description = stringResource(R.string.ai_description),
        onClick = { appViewModel.openSheet(PathState(AI_SHEET)) },
    )
}

private val Context.clipboard get() = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

/** Fails when the text is too long for Android. */
private fun Context.copy(text: String) = clipboard.setPrimaryClip(
    ClipData.newPlainText(getString(R.string.app_name), text).apply {
        // Keeps the amounts out of the preview Android shows
        description.extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
    }
)

private fun Context.share(text: String) = startActivity(
    Intent.createChooser(
        Intent(Intent.ACTION_SEND).setType(ClipDescription.MIMETYPE_TEXT_PLAIN).putExtra(Intent.EXTRA_TEXT, text),
        null,
    )
        // Mabele takes shared text too, but not from itself
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(this, MainActivity::class.java)))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
)

@Composable
fun AiSheet(
    activityResultRegistryOwner: ActivityResultRegistryOwner?,
    aiViewModel: AiViewModel = hiltViewModel(),
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val listActions = rememberListActions(appViewModel, aiViewModel)
    val pastBudgets by spendsViewModel.pastBudgets.observeAsState(emptyList())
    var withEarlier by rememberSaveable { mutableStateOf(false) }

    fun tellWhenCopied(text: String) {
        val message = if (runCatching { context.copy(text) }.isSuccess) R.string.ai_copied else R.string.ai_too_long

        appViewModel.showSnackbar(context.getString(message))
    }

    val openFile: () -> Unit = if (activityResultRegistryOwner == null) ({}) else {
        WithResultsFrom(activityResultRegistryOwner) {
            val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                if (uri != null) listActions.checkFile(uri)
            }

            // Any type, because file apps disagree on what a .csv file is
            ({ runCatching { opener.launch(arrayOf("*/*")) }.onFailure { listActions.onProblem(ListProblem.FAILED) } })
        }
    }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
        ) {
            Text(
                text = stringResource(R.string.ai),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Part(stringResource(R.string.ai_ask), stringResource(R.string.ai_ask_description))
            if (pastBudgets.isNotEmpty()) ButtonRow(
                text = stringResource(R.string.ai_with_earlier),
                iconInset = false,
                endContent = {
                    Switch(
                        modifier = Modifier.scale(0.75f),
                        checked = withEarlier,
                        onCheckedChange = { withEarlier = it },
                    )
                },
                onClick = { withEarlier = !withEarlier },
            )
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = {
                    aiViewModel.describe(withEarlier, onProblem = listActions.onProblem, onDone = {
                        if (runCatching { context.share(it) }.isFailure) {
                            appViewModel.showSnackbar(context.getString(R.string.ai_too_long))
                        }
                    })
                }) { Text(stringResource(R.string.ai_share)) }
                FilledTonalButton(onClick = {
                    aiViewModel.describe(withEarlier, onProblem = listActions.onProblem, onDone = ::tellWhenCopied)
                }) { Text(stringResource(R.string.ai_copy)) }
            }

            Part(stringResource(R.string.ai_statement), stringResource(R.string.ai_statement_description))
            ButtonRow(
                icon = painterResource(R.drawable.ic_ai),
                text = stringResource(R.string.ai_instructions),
                onClick = { aiViewModel.instructions(onProblem = listActions.onProblem, onDone = ::tellWhenCopied) },
            )
            ButtonRow(
                icon = painterResource(R.drawable.ic_apply),
                text = stringResource(R.string.ai_paste),
                onClick = {
                    val copied = runCatching {
                        context.clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                    }.getOrNull()

                    listActions.check(copied.orEmpty())
                },
            )
            ButtonRow(
                icon = painterResource(R.drawable.ic_file_download),
                text = stringResource(R.string.ai_open_file),
                onClick = openFile,
            )
            Text(
                text = stringResource(R.string.ai_privacy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun Part(title: String, description: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
    )
    Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
    )
}
