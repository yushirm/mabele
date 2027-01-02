package com.danilkinkin.buckwheat.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType

const val UNTAGGED_SHEET = "untagged"

private const val MOST_SUGGESTIONS = 9

/** Every spend without a tag, the newest first. */
fun untagged(current: List<Transaction>, currency: ExtendCurrency, others: List<PastBudget>): List<Found> =
    (current.map { Found(it, currency) } + others.flatMap { past -> past.spends.map { Found(it, past.currency) } })
        .filter { it.transaction.type == TransactionType.SPENT && it.transaction.comment.isBlank() }
        .sortedByDescending { it.transaction.date }

/** What this one could be: tags that cost exactly this before, and then the ones used most. */
fun suggestTags(spend: Transaction, all: List<Transaction>): List<String> {
    val tagged = all.filter { it.type == TransactionType.SPENT && it.comment.isNotBlank() }
    fun List<Transaction>.byUse() = groupBy { it.comment.trim().lowercase() }.values
        .sortedByDescending { it.size }
        .map { it.last().comment.trim() }

    return (tagged.filter { it.value.compareTo(spend.value) == 0 }.byUse() + tagged.byUse())
        .distinctBy { it.lowercase() }
        .take(MOST_SUGGESTIONS)
}

/** One spend at a time, with a tag in one tap. */
@Composable
fun UntaggedSheet(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val current by spendsViewModel.spends.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val closed by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val parked by spendsViewModel.parkedBudgets.observeAsState(emptyList())
    val others = closed + parked
    var skipped by remember { mutableStateOf(emptySet<Int>()) }
    var isTyping by remember { mutableStateOf(false) }
    val left = remember(current, others, currency, skipped) {
        untagged(current, currency, others).filter { it.transaction.uid !in skipped }
    }
    val spend = left.firstOrNull()
    val suggestions = remember(spend, current, others) {
        if (spend == null) emptyList() else suggestTags(spend.transaction, current + others.flatMap { it.spends })
    }
    val changed = stringResource(R.string.several_tagged)
    val undo = stringResource(R.string.remove_spent_undo)

    fun pick(tag: String) = spendsViewModel.setTags(setOf(spend!!.transaction.uid), tag) { undoTag ->
        appViewModel.showSnackbar(changed, undo, SnackbarDuration.Long) {
            if (it == SnackbarResult.ActionPerformed) undoTag()
        }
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
                text = stringResource(R.string.untagged),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            if (spend == null) {
                Text(
                    text = stringResource(R.string.untagged_none),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                return@Column
            }
            Text(
                text = pluralStringResource(R.plurals.untagged_left, left.size, left.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            SpentItem(spend.transaction, spend.currency)
            FlowRow(
                modifier = Modifier.padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                suggestions.forEach { AssistChip(onClick = { pick(it) }, label = { Text(it) }) }
                AssistChip(
                    onClick = { isTyping = true },
                    label = { Text(stringResource(R.string.several_new_tag)) },
                )
            }
            TextButton(
                onClick = { skipped = skipped + spend.transaction.uid },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) { Text(stringResource(R.string.untagged_skip)) }
        }
    }

    if (isTyping && spend != null) PickTagDialog(
        tags = suggestions,
        onPick = {
            isTyping = false
            pick(it)
        },
        onClose = { isTyping = false },
    )
}
