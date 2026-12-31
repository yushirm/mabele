package com.danilkinkin.buckwheat.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.danilkinkin.buckwheat.R

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    val context = LocalContext.current
    val title = stringResource(R.string.unlock_title)
    fun ask() = askForFingerprint(context, title, onUnlock)

    // Android ignores the question while the app isn't in front yet
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { ask() }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.locked), style = MaterialTheme.typography.headlineMedium)
            Button(onClick = { ask() }) { Text(stringResource(R.string.unlock)) }
        }
    }
}
