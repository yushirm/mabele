package com.danilkinkin.buckwheat.quick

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
import com.danilkinkin.buckwheat.editor.EditMode
import com.danilkinkin.buckwheat.editor.EditorViewModel
import com.danilkinkin.buckwheat.ui.colorOnEditor
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import java.math.BigDecimal

/** What the picked tag cost last time. A tag with a limit says what's left of that instead, in the same place. */
@Composable
fun LastTimeNote(
    spendsViewModel: SpendsViewModel = hiltViewModel(),
    editorViewModel: EditorViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val tag by editorViewModel.currentComment.observeAsState("")
    val mode by editorViewModel.mode.observeAsState(EditMode.ADD)
    val isMoneyIn by editorViewModel.isMoneyIn.observeAsState(false)
    val isCalories by editorViewModel.isCalories.observeAsState(false)
    val limits by spendsViewModel.tagLimits.observeAsState(TagLimits())
    val weekLimits by spendsViewModel.weekLimits.observeAsState(TagLimits())
    val spends by spendsViewModel.spends.observeAsState(emptyList())
    val pastBudgets by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())

    if (mode == EditMode.EDIT || isMoneyIn || isCalories || limits[tag] != null || weekLimits[tag] != null) return

    val last = remember(tag, spends, pastBudgets, currency) {
        lastTime(tag, spends + pastBudgets.filter { it.currency == currency }.flatMap { it.spends })
    } ?: return

    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()

    val day = prettyDate(last.date.toDate(), pattern = "d MMM", simplifyIfToday = false)

    Text(
        text = if (last.usual == null || last.usual.compareTo(last.cost) == 0) {
            stringResource(R.string.last_time, money(last.cost), day)
        } else {
            stringResource(R.string.last_time_usually, money(last.cost), day, money(last.usual))
        },
        style = MaterialTheme.typography.bodyMedium,
        color = colorOnEditor.copy(alpha = 0.7f),
        textAlign = TextAlign.End,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 8.dp),
    )
}
