package com.danilkinkin.buckwheat.swap

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.base.WithResultsFrom
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.util.numberFormat
import java.io.File

const val SWAP_SHEET = "swap"

/** Two people, one budget, and no server in between: they send each other a file. */
@Composable
fun SwapSheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
    activityResultRegistryOwner: ActivityResultRegistryOwner? = null,
) {
    val context = LocalContext.current
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    var toAdd by remember { mutableStateOf<Swap?>(null) }

    fun say(text: Int) = appViewModel.showSnackbar(context.getString(text))

    fun read(uri: Uri) = spendsViewModel.readSwap(
        uri,
        onRead = { toAdd = it },
        onProblem = { isOtherCurrency -> say(if (isOtherCurrency) R.string.swap_other_currency else R.string.swap_not_valid) },
    )

    val open: () -> Unit = if (activityResultRegistryOwner == null) ({}) else WithResultsFrom(activityResultRegistryOwner) {
        val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) read(uri)
        }

        // Any type, because file apps disagree on what a .json file is. The content is checked.
        val pick: () -> Unit = {
            runCatching { opener.launch(arrayOf("*/*")) }.onFailure { say(R.string.swap_not_valid) }
        }
        pick
    }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.swap),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 24.dp),
            )
            listOf(R.string.swap_step_one, R.string.swap_step_two, R.string.swap_step_three).forEach {
                Text(stringResource(it), style = MaterialTheme.typography.bodyLarge)
            }
            Button(
                onClick = {
                    spendsViewModel.writeSwap { text ->
                        runCatching { context.shareSwap(text) }.onFailure { say(R.string.swap_failed) }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.swap_send)) }
            FilledTonalButton(onClick = open, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.swap_read))
            }
            Text(
                text = stringResource(R.string.swap_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    toAdd?.let { swap ->
        SwapDialog(
            swap = swap,
            difference = numberFormat(context, swap.difference, currency).trim(),
            onAdd = {
                toAdd = null
                spendsViewModel.addSwap(swap) { undo ->
                    appViewModel.showSnackbar(
                        message = context.getString(R.string.swap_added),
                        actionLabel = context.getString(R.string.remove_spent_undo),
                        duration = SnackbarDuration.Long,
                    ) { if (it == SnackbarResult.ActionPerformed) undo() }
                }
            },
            onClose = { toAdd = null },
        )
    }
}

@Composable
fun SwapDialog(swap: Swap, difference: String, onAdd: () -> Unit, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(if (swap.isEmpty) R.string.swap_same else R.string.swap_found)) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (swap.new.isNotEmpty()) Text(pluralStringResource(R.plurals.swap_new, swap.new.size, swap.new.size))
            if (swap.changed.isNotEmpty()) {
                Text(pluralStringResource(R.plurals.swap_changed, swap.changed.size, swap.changed.size))
            }
            if (!swap.isEmpty) Text(stringResource(R.string.swap_difference, difference))
            if (swap.differs.isNotEmpty()) {
                Text(pluralStringResource(R.plurals.swap_differs, swap.differs.size, swap.differs.size))
            }
            if (swap.outside > 0) Text(pluralStringResource(R.plurals.swap_outside, swap.outside, swap.outside))
        }
    },
    confirmButton = {
        TextButton(onClick = if (swap.isEmpty) onClose else onAdd) {
            Text(stringResource(if (swap.isEmpty) R.string.accept else R.string.swap_add))
        }
    },
    dismissButton = if (swap.isEmpty) null else {
        { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } }
    },
)

private fun Context.shareSwap(text: String) {
    val file = File(cacheDir, "shared").apply { mkdirs() }.resolve("mabele-spends.json")
    file.writeText(text)
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)

    startActivity(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND)
                .setType("application/json")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .apply { clipData = ClipData.newRawUri(file.name, uri) }
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            null,
        )
    )
}
