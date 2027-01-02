package com.danilkinkin.buckwheat.details

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.editor.EditMode
import com.danilkinkin.buckwheat.editor.EditorSwitch
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.history.AMOUNT
import com.danilkinkin.buckwheat.history.readLimit
import com.danilkinkin.buckwheat.util.numberFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal

/** Everything about a spend that isn't its amount, tag or day. */
@Composable
fun DetailsButton(
    spendsViewModel: SpendsViewModel,
    editorViewModel: EditorViewModel,
    appViewModel: AppViewModel,
) {
    val note by editorViewModel.note.observeAsState("")
    val photo by editorViewModel.photo.observeAsState()
    val isSpread by editorViewModel.isSpread.observeAsState(false)
    var isOpen by rememberSaveable { mutableStateOf(false) }

    EditorSwitch(
        isOn = note.isNotBlank() || photo != null || isSpread,
        label = stringResource(R.string.details),
        onChange = { isOpen = true },
    )

    if (isOpen) DetailsDialog(spendsViewModel, editorViewModel, appViewModel, onClose = { isOpen = false })
}

@Composable
private fun DetailsDialog(
    spendsViewModel: SpendsViewModel,
    editorViewModel: EditorViewModel,
    appViewModel: AppViewModel,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos = remember { SlipPhotos(context) }
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val note by editorViewModel.note.observeAsState("")
    val photo by editorViewModel.photo.observeAsState()
    val isSpread by editorViewModel.isSpread.observeAsState(false)
    val tag by editorViewModel.currentComment.observeAsState("")
    val isNew = editorViewModel.mode.value == EditMode.ADD
    var isDividing by rememberSaveable { mutableStateOf(false) }
    val failed = stringResource(R.string.photo_failed)
    val divided = stringResource(R.string.slip_logged)
    val undo = stringResource(R.string.remove_spent_undo)

    fun keep(uri: android.net.Uri) {
        scope.launch {
            val name = withContext(Dispatchers.IO) { runCatching { photos.keep(uri) }.getOrNull() }

            if (name == null) appViewModel.showSnackbar(failed) else editorViewModel.photo.value = name
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) keep(photos.placeForCamera())
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) keep(uri)
    }

    if (isDividing) {
        SlipDialog(
            total = editorViewModel.currentSpent,
            firstTag = tag,
            currency = currency,
            onSave = { parts ->
                val date = editorViewModel.dateOfNewSpend()

                spendsViewModel.logAll(
                    parts.map {
                        Transaction(
                            type = TransactionType.SPENT,
                            value = it.amount,
                            date = date,
                            comment = it.tag.trim(),
                            isSpread = isSpread,
                            note = note.trim(),
                            photo = photo,
                        )
                    }
                ) { undoAll ->
                    appViewModel.showSnackbar(divided, undo, SnackbarDuration.Long) {
                        if (it == SnackbarResult.ActionPerformed) undoAll()
                    }
                }
                onClose()
                editorViewModel.resetEditingSpent()
            },
            onClose = { isDividing = false },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.details)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(isSpread, role = Role.Checkbox) { editorViewModel.isSpread.value = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = isSpread, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                    Column {
                        Text(stringResource(R.string.spread), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.spread_description), style = MaterialTheme.typography.bodySmall)
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { editorViewModel.note.value = it },
                    label = { Text(stringResource(R.string.note)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                photo?.let { Photo(it, photos) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (photo == null) {
                        FilledTonalButton(onClick = {
                            // Not every phone has an app for it
                            runCatching { camera.launch(photos.placeForCamera()) }
                                .onFailure { appViewModel.showSnackbar(failed) }
                        }) { Text(stringResource(R.string.photo_take)) }
                        FilledTonalButton(onClick = {
                            runCatching {
                                gallery.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }.onFailure { appViewModel.showSnackbar(failed) }
                        }) { Text(stringResource(R.string.photo_pick)) }
                    } else {
                        TextButton(onClick = { editorViewModel.photo.value = null }) {
                            Text(stringResource(R.string.photo_remove))
                        }
                    }
                    if (isNew) FilledTonalButton(onClick = { isDividing = true }) {
                        Text(stringResource(R.string.slip_divide))
                    }
                }
                if (photo != null) Text(
                    stringResource(R.string.photo_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.done)) } },
    )
}

@Composable
private fun Photo(name: String, photos: SlipPhotos) {
    val bitmap by produceState<Result<Bitmap?>?>(null, name) {
        value = withContext(Dispatchers.IO) { runCatching { photos.open(name) } }
    }
    val result = bitmap ?: return
    val picture = result.getOrNull()

    if (picture == null) Text(stringResource(R.string.photo_gone)) else Image(
        bitmap = picture.asImageBitmap(),
        contentDescription = stringResource(R.string.photo),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp),
    )
}

private class TypedPart {
    var amount by mutableStateOf("")
    var tag by mutableStateOf("")

    val isEmpty get() = amount.isBlank() && tag.isBlank()

    fun read(): SlipPart? = readLimit(amount)?.let { SlipPart(it, tag) }?.takeIf { tag.isNotBlank() }
}

/** One slip with more than one kind of thing on it. */
@Composable
private fun SlipDialog(
    total: BigDecimal,
    firstTag: String,
    currency: ExtendCurrency,
    onSave: (List<SlipPart>) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val typed = remember { mutableStateListOf(TypedPart()) }
    val filled = typed.filter { !it.isEmpty }
    val others = filled.mapNotNull { it.read() }
    val parts = divideSlip(total, firstTag, others)

    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.slip_title, money(total))) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                typed.forEach { part ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = part.amount,
                            onValueChange = { if (AMOUNT.matches(it)) part.amount = it },
                            label = { Text(stringResource(R.string.bill_amount)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = part.tag,
                            onValueChange = { part.tag = it },
                            label = { Text(stringResource(R.string.favourite_tag)) },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f),
                        )
                    }
                }
                TextButton(onClick = { typed.add(TypedPart()) }) { Text(stringResource(R.string.slip_more)) }
                Text(
                    when {
                        parts == null -> stringResource(R.string.slip_too_much)
                        parts.size == others.size -> stringResource(R.string.slip_nothing_left)
                        else -> stringResource(
                            R.string.slip_rest,
                            money(parts.first().amount),
                            firstTag.ifBlank { stringResource(R.string.without_tag) },
                        )
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                // Half a line would be left out without a word
                enabled = parts != null && others.isNotEmpty() && others.size == filled.size,
                onClick = { onSave(parts!!) },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
