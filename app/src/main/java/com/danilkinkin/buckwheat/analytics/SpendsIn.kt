package com.danilkinkin.buckwheat.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate

const val SPENDS_IN_SHEET = "spendsIn"
const val SPENDS_IN_TITLE = "title"
const val SPENDS_IN_SPENDS = "spends"

/** Shows what an amount is made of. */
fun AppViewModel.openSpendsIn(title: String, spends: List<Transaction>) =
    openSheet(PathState(SPENDS_IN_SHEET, mapOf(SPENDS_IN_TITLE to title, SPENDS_IN_SPENDS to spends)))

/** Lunch and lunch are the same tag. */
fun List<Transaction>.taggedWith(tag: String) = filter { it.comment.trim().equals(tag.trim(), ignoreCase = true) }

/** The newest first. */
@Composable
fun SpendsIn(title: String, spends: List<Transaction>, currency: ExtendCurrency) {
    val context = LocalContext.current
    val sorted = remember(spends) { spends.sortedByDescending { it.date } }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f),
            contentPadding = PaddingValues(
                start = 24.dp, end = 24.dp, top = 24.dp,
                bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = pluralStringResource(
                            R.plurals.spends_in, sorted.size, sorted.size,
                            numberFormat(context, sorted.total(), currency).trim(),
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(sorted) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = prettyDate(it.date, pattern = "EEE d MMM yyyy"),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        val about = listOf(it.comment.trim(), it.note.trim()).filter { text -> text.isNotEmpty() && text != title }
                        if (about.isNotEmpty()) Text(
                            text = about.joinToString(", "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(numberFormat(context, it.value, currency).trim(), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}
