package com.danilkinkin.buckwheat.editor.tagging

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.TagLimits
import com.danilkinkin.buckwheat.data.isInWeekOf
import com.danilkinkin.buckwheat.data.spentOn
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.ui.colorOnEditor
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat

/** What the limit of the picked tag leaves, with the amount being typed already taken off. */
@Composable
fun TagLimitNote(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
) {
    val limits by spendsViewModel.tagLimits.observeAsState(TagLimits())
    val tag by editorViewModel.currentComment.observeAsState("")
    val spends by spendsViewModel.spends.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val isMoneyIn by editorViewModel.isMoneyIn.observeAsState(false)
    val isCalories by editorViewModel.isCalories.observeAsState(false)
    // currentSpent can't be watched itself, and it changes together with these
    val typed by editorViewModel.rawSpentValue.observeAsState("")
    val addends by editorViewModel.addends.observeAsState(emptyList())

    val weekLimits by spendsViewModel.weekLimits.observeAsState(TagLimits())
    val closed by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val today = dayNow()

    val limit = limits[tag]
    val weekLimit = weekLimits[tag]
    if ((limit == null && weekLimit == null) || isMoneyIn || isCalories) return

    val typing = remember(typed, addends, tag) { editorViewModel.currentSpent }
    // The spend being changed is in the list already
    val others = spends.filter { it.uid != editorViewModel.editedTransaction?.uid }
    val ofTheBudget = limit?.let { it - others.spentOn(tag) - typing }
    // A week can start in the budget before this one
    val ofTheWeek = weekLimit?.let {
        val thisWeek = (others + closed.filter { past -> past.currency == currency }.flatMap { past -> past.spends })
            .filter { spend -> isInWeekOf(today, spend) }
        it - thisWeek.spentOn(tag) - typing
    }
    // The one that's tighter
    val isForWeek = ofTheWeek != null && (ofTheBudget == null || ofTheWeek < ofTheBudget)
    val left = (if (isForWeek) ofTheWeek else ofTheBudget)!!
    val amount = numberFormat(LocalContext.current, left.abs(), currency).trim()

    Text(
        text = stringResource(
            when {
                left.signum() < 0 -> if (isForWeek) R.string.tag_limit_over_week else R.string.tag_limit_over
                else -> if (isForWeek) R.string.tag_limit_left_week else R.string.tag_limit_left
            },
            amount,
            tag,
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = if (left.signum() < 0) MaterialTheme.colorScheme.error else colorOnEditor.copy(alpha = 0.7f),
        textAlign = TextAlign.End,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 8.dp),
    )
}
