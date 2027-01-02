package com.danilkinkin.buckwheat.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow

private const val SHORTEST_PASSWORD = 8

/** Locks the backups from now on, also the automatic ones. */
@Composable
fun LockBackupsRow(backupViewModel: BackupViewModel) {
    val isLocking by backupViewModel.isLocking.observeAsState(false)
    var isAsking by remember { mutableStateOf(false) }

    fun switch(on: Boolean) = if (on) isAsking = true else backupViewModel.setPassword(null)

    ButtonRow(
        icon = painterResource(R.drawable.ic_lock),
        text = stringResource(R.string.lock_backups),
        description = stringResource(R.string.lock_backups_description),
        endContent = {
            Switch(modifier = Modifier.scale(0.75f), checked = isLocking, onCheckedChange = ::switch)
        },
        onClick = { switch(!isLocking) },
    )
    if (isAsking) NewPasswordDialog(
        onSave = {
            isAsking = false
            backupViewModel.setPassword(it)
        },
        onClose = { isAsking = false },
    )
}

@Composable
private fun PasswordField(text: String, onChange: (String) -> Unit, label: Int, error: Int? = null) = OutlinedTextField(
    value = text,
    onValueChange = onChange,
    label = { Text(stringResource(label)) },
    isError = error != null,
    supportingText = error?.let { { Text(stringResource(it)) } },
    visualTransformation = PasswordVisualTransformation(),
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
)

@Composable
private fun NewPasswordDialog(onSave: (String) -> Unit, onClose: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val isShort = password.isNotEmpty() && password.length < SHORTEST_PASSWORD

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.lock_backups)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.lock_backups_warning))
                PasswordField(
                    password, { password = it }, R.string.password, if (isShort) R.string.password_short else null,
                )
                PasswordField(
                    again,
                    { again = it },
                    R.string.password_again,
                    if (again.isNotEmpty() && !password.startsWith(again)) R.string.password_differs else null,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = password.length >= SHORTEST_PASSWORD && password == again,
                onClick = { onSave(password) },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun UnlockDialog(isWrong: Boolean, onUnlock: (String) -> Unit, onClose: () -> Unit) {
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.unlock_backup)) },
        text = {
            PasswordField(
                password, { password = it }, R.string.password, if (isWrong) R.string.password_wrong else null,
            )
        },
        confirmButton = {
            TextButton(enabled = password.isNotEmpty(), onClick = { onUnlock(password) }) {
                Text(stringResource(R.string.unlock_open))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
