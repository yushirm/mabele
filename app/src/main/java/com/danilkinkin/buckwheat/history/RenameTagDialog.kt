package com.danilkinkin.buckwheat.history

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.danilkinkin.buckwheat.R

@Composable
fun RenameTagDialog(tag: String, otherTags: List<String>, onRename: (String) -> Unit, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(tag) }
    // Joining takes the other tag's spelling, or there would be Food and food
    val other = otherTags.find { it.equals(name.trim(), ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.rename_tag)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                supportingText = {
                    Text(other?.let { stringResource(R.string.rename_tag_joins, it) }
                        ?: stringResource(R.string.rename_tag_hint))
                },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && name.trim() != tag,
                onClick = { onRename(other ?: name.trim()) },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
        },
    )
}
