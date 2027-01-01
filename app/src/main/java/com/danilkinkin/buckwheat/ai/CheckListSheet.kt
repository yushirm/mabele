package com.danilkinkin.buckwheat.ai

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.history.HistoryDateDivider
import com.danilkinkin.buckwheat.settings.SETTINGS_SHEET
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.wallet.WALLET_SHEET
import java.math.BigDecimal

const val CHECK_LIST_SHEET = "checkList"

private const val MOST_LINES_SHOWN = 5

class ListActions(
    val check: (String) -> Unit,
    val checkFile: (Uri) -> Unit,
    val onProblem: (ListProblem) -> Unit,
)

/** Reads a list and opens the sheet to check it, or says what's wrong. */
@Composable
fun rememberListActions(
    appViewModel: AppViewModel = hiltViewModel(),
    aiViewModel: AiViewModel = hiltViewModel(),
): ListActions {
    val context = LocalContext.current

    return remember(appViewModel, aiViewModel, context) {
        val open = { appViewModel.openSheet(PathState(CHECK_LIST_SHEET)) }
        val onProblem = { problem: ListProblem ->
            appViewModel.showSnackbar(
                context.getString(
                    when (problem) {
                        ListProblem.NO_LIST -> R.string.ai_no_list
                        ListProblem.NO_BUDGET -> R.string.ai_no_budget
                        ListProblem.FAILED -> R.string.ai_failed
                    }
                )
            )
        }

        ListActions(
            check = { aiViewModel.readText(it, open, onProblem) },
            checkFile = { aiViewModel.readFile(it, open, onProblem) },
            onProblem = onProblem,
        )
    }
}

@Composable
fun CheckListSheet(
    aiViewModel: AiViewModel = hiltViewModel(),
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val onProblem = rememberListActions(appViewModel, aiViewModel).onProblem
    val list by aiViewModel.toCheck.observeAsState()
    val picked by aiViewModel.picked.observeAsState(emptySet())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())

    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding())
        ) {
            Text(
                text = stringResource(R.string.list_check),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )

            val shown = list
            if (shown == null) {
                // Android restarted the app in the background, or it has just been added
                Text(
                    text = stringResource(R.string.list_gone),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                )
                return@Column
            }

            LazyColumn(Modifier.weight(1f)) {
                item("notes") { Notes(shown) }
                itemsIndexed(shown.spends) { index, it ->
                    if (shown.spends.getOrNull(index - 1)?.spend?.date != it.spend.date) {
                        HistoryDateDivider(it.spend.date)
                    }
                    ButtonRow(
                        text = it.spend.tag.ifEmpty { stringResource(R.string.list_no_tag) },
                        description = whyOff(it),
                        iconInset = false,
                        endCaption = (if (it.spend.isMoneyIn) "+ " else "") + money(it.spend.amount),
                        endContent = { Checkbox(checked = index in picked, onCheckedChange = { aiViewModel.pick(index) }) },
                        onClick = { aiViewModel.pick(index) },
                    )
                }
            }

            val (moneyIn, spends) = shown.spends
                .filterIndexed { index, _ -> index in picked }
                .partition { it.spend.isMoneyIn }

            fun total(of: List<CheckedSpend>) = money(of.fold(BigDecimal.ZERO) { sum, it -> sum + it.spend.amount })

            if (picked.isNotEmpty()) Text(
                text = listOfNotNull(
                    if (spends.isEmpty()) null else stringResource(R.string.list_spent_total, total(spends)),
                    if (moneyIn.isEmpty()) null else stringResource(R.string.list_money_in_total, total(moneyIn)),
                ).joinToString(", "),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
            )
            Button(
                enabled = picked.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                onClick = {
                    aiViewModel.add(
                        onAdded = { count, undo ->
                            listOf(CHECK_LIST_SHEET, AI_SHEET, SETTINGS_SHEET, WALLET_SHEET)
                                .forEach { appViewModel.closeSheet(it) }
                            appViewModel.showSnackbar(
                                message = context.resources.getQuantityString(R.plurals.list_added, count, count),
                                actionLabel = context.getString(R.string.remove_spent_undo),
                                duration = SnackbarDuration.Long,
                            ) { if (it == SnackbarResult.ActionPerformed) undo() }
                        },
                        onProblem = onProblem,
                    )
                },
            ) {
                Text(
                    if (picked.isEmpty()) stringResource(R.string.list_add_nothing)
                    else stringResource(R.string.list_add, picked.size)
                )
            }
        }
    }
}

@Composable
private fun whyOff(it: CheckedSpend): String? = when (it.check) {
    Check.THERE -> stringResource(R.string.list_there)
    Check.MAYBE_THERE -> {
        val day = prettyDate(it.logged!!.date, pattern = "d MMMM")
        val tag = it.logged.comment.trim()

        if (tag.isEmpty()) stringResource(R.string.list_maybe_there_no_tag, day)
        else stringResource(R.string.list_maybe_there, tag, day)
    }
    Check.NEW -> if (it.spend.isMoneyIn) stringResource(R.string.list_money_in) else null
}

@Composable
private fun Notes(list: ListToCheck) = Column(Modifier.padding(horizontal = 24.dp)) {
    if (list.outside > 0) Text(
        text = pluralStringResource(R.plurals.list_outside, list.outside, list.outside),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    if (list.notUnderstood.isNotEmpty()) {
        val count = list.notUnderstood.size

        Text(
            text = pluralStringResource(R.plurals.list_not_understood, count, count),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        list.notUnderstood.take(MOST_LINES_SHOWN).forEach {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
