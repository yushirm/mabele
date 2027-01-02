package com.danilkinkin.buckwheat.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.analytics.SpentAMonthCard
import com.danilkinkin.buckwheat.analytics.nameOf
import com.danilkinkin.buckwheat.analytics.spentAMonth
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.TagLimits
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.data.entities.UsualSpend
import com.danilkinkin.buckwheat.data.spentOn
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.taglook.TagLook
import com.danilkinkin.buckwheat.taglook.of
import com.danilkinkin.buckwheat.taglook.withEmoji
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.shareText
import com.danilkinkin.buckwheat.util.toLocalDate
import com.danilkinkin.buckwheat.wallet.WALLET_SHEET
import java.math.BigDecimal
import java.time.YearMonth

const val FIND_SPENDS_SHEET = "findSpends"

@Composable
fun FindSpends(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val current by spendsViewModel.history.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val closed by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val parked by spendsViewModel.parkedBudgets.observeAsState(emptyList())
    val pastBudgets = closed + parked
    val looks by spendsViewModel.tagLooks.observeAsState(emptyList())
    val limits by spendsViewModel.tagLimits.observeAsState(TagLimits())
    val weekLimits by spendsViewModel.weekLimits.observeAsState(TagLimits())
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    var isRenaming by remember { mutableStateOf(false) }
    // Null when they aren't being picked
    var picked by remember { mutableStateOf<Set<Int>?>(null) }
    var isTagging by remember { mutableStateOf(false) }

    var monthText by rememberSaveable { mutableStateOf<String?>(null) }
    val months = remember(current, pastBudgets) { monthsWithSpends(current, pastBudgets) }
    // Its last spend may be gone
    val month = monthText?.let { YearMonth.parse(it) }?.takeIf { it in months }

    var isBiggestFirst by rememberSaveable { mutableStateOf(false) }

    val found = remember(query, current, currency, pastBudgets, month, isBiggestFirst) {
        findSpends(query, current, currency, pastBudgets, month)
            .let { if (isBiggestFirst) it.sortedByDescending { spend -> spend.transaction.value } else it }
    }
    val tags = remember(current, currency, pastBudgets, month) {
        tagTotals(current, currency, pastBudgets, month)
    }
    val untaggedCount = remember(current, currency, pastBudgets) { untagged(current, currency, pastBudgets).size }
    val tag = tags.find { it.tag.equals(query.trim(), ignoreCase = true) }?.tag
    val spends = found.filter { it.transaction.type == TransactionType.SPENT }

    val renamed = stringResource(R.string.tag_renamed)
    val severalTagged = stringResource(R.string.several_tagged)
    val severalDeleted = stringResource(R.string.several_deleted)
    val undo = stringResource(R.string.remove_spent_undo)

    fun offerUndo(message: String, onUndo: () -> Unit) =
        appViewModel.showSnackbar(message, undo, SnackbarDuration.Long) {
            if (it == SnackbarResult.ActionPerformed) onUndo()
        }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .imePadding()
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    // Nothing that's out of sight should change
                    picked = null
                },
                label = { Text(stringResource(R.string.find_spends_hint)) },
                trailingIcon = if (tag == null) null else {
                    {
                        IconButton(onClick = { isRenaming = true }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_edit),
                                contentDescription = stringResource(R.string.edit_tag),
                            )
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp)
                    .focusRequester(focusRequester),
            )
            if (months.size > 1) MonthChips(months, month, onPick = {
                monthText = it?.toString()
                picked = null
            })
            if (query.isNotBlank()) {
                // Adding up different currencies would be nonsense
                val total = if (spends.distinctBy { it.currency }.size == 1) {
                    numberFormat(
                        context,
                        spends.fold(BigDecimal.ZERO) { sum, it -> sum + it.transaction.value },
                        spends.first().currency,
                    ).trim()
                } else {
                    null
                }
                val summary = when {
                    found.isEmpty() -> stringResource(R.string.found_nothing)
                    total != null -> pluralStringResource(
                        R.plurals.found_spends, spends.size, spends.size,
                    ) + ", " + total
                    else -> pluralStringResource(R.plurals.found_spends, spends.size, spends.size)
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                val chosen = picked
                if (chosen != null) PickedRow(
                    picked = spends.filter { it.transaction.uid in chosen }.map { it.transaction },
                    onAll = { picked = spends.map { it.transaction.uid }.toSet() },
                    onTag = { isTagging = true },
                    onDelete = {
                        picked = null
                        spendsViewModel.removeMany(chosen) { undoRemove -> offerUndo(severalDeleted, undoRemove) }
                    },
                    onCancel = { picked = null },
                ) else if (found.size > 1) FlowRow(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (spends.size > 1) AssistChip(
                        onClick = { picked = emptySet() },
                        label = { Text(stringResource(R.string.several)) },
                    )
                    FilterChip(
                        selected = isBiggestFirst,
                        onClick = { isBiggestFirst = !isBiggestFirst },
                        label = { Text(stringResource(R.string.biggest_first)) },
                    )
                    AssistChip(
                        onClick = {
                            val title = listOfNotNull(query.trim(), month?.let { nameOf(it) }, summary).joinToString(", ")
                            val text = foundAsText(found, title) {
                                numberFormat(context, it.transaction.value, it.currency).trim()
                            }

                            if (runCatching { context.shareText(text) }.isFailure) {
                                appViewModel.showSnackbar(context.getString(R.string.ai_too_long))
                            }
                        },
                        label = { Text(stringResource(R.string.ai_share)) },
                    )
                }
                if (spends.isNotEmpty() && chosen == null) Text(
                    text = stringResource(R.string.log_again_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
            LazyColumn(Modifier.padding(bottom = LocalWindowInsets.current.calculateBottomPadding())) {
                if (query.isBlank()) {
                    if (untaggedCount > 0 && month == null) item("untagged") {
                        ButtonRow(
                            icon = painterResource(R.drawable.ic_label),
                            text = stringResource(R.string.untagged),
                            description = pluralStringResource(R.plurals.found_spends, untaggedCount, untaggedCount),
                            onClick = { appViewModel.openSheet(PathState(UNTAGGED_SHEET)) },
                        )
                    }
                    if (tags.isNotEmpty()) item("tags") {
                        Text(
                            text = stringResource(R.string.all_tags),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        )
                    }
                    items(tags) {
                        ButtonRow(
                            icon = painterResource(R.drawable.ic_label),
                            text = withEmoji(it.tag),
                            description = limits[it.tag]?.takeIf { _ -> it.currency == currency && month == null }?.let { limit ->
                                stringResource(
                                    R.string.tag_limit_used,
                                    numberFormat(context, current.spentOn(it.tag), currency).trim(),
                                    numberFormat(context, limit, currency).trim(),
                                )
                            } ?: pluralStringResource(R.plurals.found_spends, it.count, it.count),
                            endCaption = numberFormat(context, it.total, it.currency).trim(),
                            onClick = { query = it.tag },
                        )
                    }
                }
                val overTime = if (tag == null || month != null) emptyList() else
                    spentAMonth(current, currency, pastBudgets, tag)
                if (overTime.isNotEmpty()) item("overTime") {
                    SpentAMonthCard(overTime, currency, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                itemsIndexed(found, key = { _, it -> it.transaction.uid }) { index, it ->
                    val day = it.transaction.date.toLocalDate()

                    if (found.getOrNull(index - 1)?.transaction?.date?.toLocalDate() != day) {
                        HistoryDateDivider(day)
                    }
                    val chosen = picked
                    val uid = it.transaction.uid
                    if (chosen != null && it.transaction.type == TransactionType.SPENT) Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.toggleable(
                            value = uid in chosen,
                            role = Role.Checkbox,
                            onValueChange = { on -> picked = if (on) chosen + uid else chosen - uid },
                        ),
                    ) {
                        Checkbox(uid in chosen, onCheckedChange = null, Modifier.padding(start = 24.dp))
                        SpentItem(it.transaction, it.currency, Modifier.weight(1f))
                    } else SpentItem(
                        transaction = it.transaction,
                        currency = it.currency,
                        // What it cost, before anything came back
                        modifier = if (chosen != null || it.transaction.type != TransactionType.SPENT) Modifier else Modifier.clickable {
                            editorViewModel.resetEditingSpent()
                            editorViewModel.fillIn(
                                UsualSpend(it.transaction.value + it.transaction.refunded, it.transaction.comment)
                            )
                            appViewModel.closeSheet(FIND_SPENDS_SHEET)
                            appViewModel.closeSheet(WALLET_SHEET)
                        },
                    )
                }
            }
        }
    }

    if (isTagging) PickTagDialog(
        tags = tags.map { it.tag },
        onPick = {
            val chosen = picked.orEmpty()
            isTagging = false
            picked = null
            spendsViewModel.setTags(chosen, it) { undoTags -> offerUndo(severalTagged, undoTags) }
        },
        onClose = { isTagging = false },
    )

    if (isRenaming && tag != null) EditTagDialog(
        tag = tag,
        limit = limits[tag],
        weekLimit = weekLimits[tag],
        currency = currency,
        otherTags = tags.map { it.tag } - tag,
        look = looks.of(tag) ?: TagLook(tag),
        onSave = save@{ newName, limit, weekLimit, look ->
            isRenaming = false
            if (limit != limits[tag]) spendsViewModel.setTagLimit(tag, limit)
            if (weekLimit != weekLimits[tag]) spendsViewModel.setWeekLimit(tag, weekLimit)
            // Before the new name, because the look goes along with that
            if (look != (looks.of(tag) ?: TagLook(tag))) spendsViewModel.setTagLook(look)
            if (newName == tag) return@save

            query = newName
            spendsViewModel.renameTag(tag, newName) { undoRename -> offerUndo(renamed, undoRename) }
        },
        onClose = { isRenaming = false },
    )
}

@Composable
private fun MonthChips(months: List<YearMonth>, picked: YearMonth?, onPick: (YearMonth?) -> Unit) = LazyRow(
    contentPadding = PaddingValues(horizontal = 24.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    item {
        FilterChip(
            selected = picked == null,
            onClick = { onPick(null) },
            label = { Text(stringResource(R.string.any_month)) },
        )
    }
    items(months) {
        FilterChip(
            selected = it == picked,
            onClick = { onPick(it) },
            label = { Text(nameOf(it)) },
        )
    }
}
