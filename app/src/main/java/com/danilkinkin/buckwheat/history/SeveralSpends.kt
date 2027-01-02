package com.danilkinkin.buckwheat.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.entities.Transaction

private const val MOST_TAGS = 8

/** What can be done with the spends that are picked. */
@Composable
fun PickedRow(
    picked: List<Transaction>,
    onAll: () -> Unit,
    onTag: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) = Column(Modifier.padding(horizontal = 24.dp)) {
    // What a past budget cost is over and done with
    val isInPast = picked.any { it.periodId != null }

    Text(
        text = pluralStringResource(R.plurals.several_picked, picked.size, picked.size),
        style = MaterialTheme.typography.bodyLarge,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(onClick = onAll, label = { Text(stringResource(R.string.several_all)) })
        AssistChip(
            onClick = onTag,
            enabled = picked.isNotEmpty(),
            label = { Text(stringResource(R.string.several_tag)) },
        )
        AssistChip(
            onClick = onDelete,
            enabled = picked.isNotEmpty() && !isInPast,
            label = { Text(stringResource(R.string.delete)) },
        )
        AssistChip(onClick = onCancel, label = { Text(stringResource(R.string.cancel)) })
    }
    if (isInPast) Text(
        text = stringResource(R.string.several_in_past),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun PickTagDialog(tags: List<String>, onPick: (String) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.several_tag)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.several_new_tag)) },
                    singleLine = true,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.filter { it.contains(text.trim(), ignoreCase = true) }.take(MOST_TAGS).forEach {
                        AssistChip(onClick = { onPick(it) }, label = { Text(it) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { onPick(text.trim()) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
