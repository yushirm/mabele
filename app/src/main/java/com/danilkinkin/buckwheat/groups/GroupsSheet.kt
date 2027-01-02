package com.danilkinkin.buckwheat.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.analytics.Bar
import com.danilkinkin.buckwheat.analytics.BarsCard
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.base.TYPING_DIALOG
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.util.numberFormat
import java.math.BigDecimal
import java.math.RoundingMode

const val GROUPS_SHEET = "tagGroups"

/** Tags that belong together. The summary adds them up. */
@Composable
fun GroupsSheet(spendsViewModel: SpendsViewModel = hiltViewModel()) {
    val groups by spendsViewModel.tagGroups.observeAsState(emptyList())
    val tags by spendsViewModel.tags.observeAsState(emptyList())
    var isAdding by remember { mutableStateOf(false) }
    var changing by remember { mutableStateOf<TagGroup?>(null) }

    fun close() {
        isAdding = false
        changing = null
    }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
        ) {
            Text(
                text = stringResource(R.string.groups),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Text(
                text = stringResource(if (tags.isEmpty()) R.string.groups_no_tags else R.string.groups_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            if (tags.isNotEmpty()) Button(
                onClick = { isAdding = true },
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            ) { Text(stringResource(R.string.groups_add)) }
            groups.forEach {
                ButtonRow(text = it.name, description = it.tags.joinToString(), onClick = { changing = it })
            }
        }
    }

    if (isAdding || changing != null) GroupDialog(
        group = changing,
        tags = tags,
        taken = (groups - setOfNotNull(changing)).map { it.name },
        onSave = { group ->
            val old = changing
            spendsViewModel.changeTagGroups { it.with(group, old) }
            close()
        },
        onDelete = {
            val old = changing
            spendsViewModel.changeTagGroups { it.filter { group -> group != old } }
            close()
        },
        onClose = ::close,
    )
}

@Composable
private fun GroupDialog(
    group: TagGroup?,
    tags: List<String>,
    taken: List<String>,
    onSave: (TagGroup) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    var name by remember { mutableStateOf(group?.name.orEmpty()) }
    var picked by remember { mutableStateOf(group?.tags.orEmpty()) }
    val isTaken = taken.any { it.equals(name.trim(), ignoreCase = true) }
    // One that isn't used any more can still be in the group
    val all = (group?.tags.orEmpty() + tags.map { it.trim() }.filter { it.isNotEmpty() }).distinctBy { it.lowercase() }

    AlertDialog(
        modifier = Modifier.imePadding(),
        properties = TYPING_DIALOG,
        onDismissRequest = onClose,
        title = { Text(stringResource(if (group == null) R.string.groups_add else R.string.groups_change)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.groups_name)) },
                    isError = isTaken,
                    singleLine = true,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    all.forEach { tag ->
                        val isPicked = picked.any { it.equals(tag, ignoreCase = true) }

                        FilterChip(
                            selected = isPicked,
                            onClick = {
                                picked = if (isPicked) picked.filter { !it.equals(tag, ignoreCase = true) } else picked + tag
                            },
                            label = { Text(tag) },
                        )
                    }
                }
                if (group != null) TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.groups_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && !isTaken && picked.isNotEmpty(),
                onClick = { onSave(TagGroup(name.trim(), picked)) },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun GroupsCard(
    totals: List<GroupTotal>,
    currency: ExtendCurrency,
    modifier: Modifier = Modifier,
    /** Gets null for everything that isn't in a group. */
    onOpen: ((name: String?) -> Unit)? = null,
) {
    val context = LocalContext.current
    val all = totals.fold(BigDecimal.ZERO) { sum, it -> sum + it.spent }

    BarsCard(
        title = stringResource(R.string.groups_card),
        bars = totals.map {
            Bar(
                label = it.name ?: stringResource(R.string.groups_rest),
                value = numberFormat(context, it.spent, currency).trim(),
                share = it.spent.divide(all, 4, RoundingMode.HALF_EVEN).toFloat(),
                onClick = onOpen?.let { open -> { open(it.name) } },
            )
        },
        modifier = modifier,
    )
}
