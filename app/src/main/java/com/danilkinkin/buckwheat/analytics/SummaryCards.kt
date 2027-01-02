package com.danilkinkin.buckwheat.analytics

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.data.AppViewModel

const val SUMMARY_CARDS_SHEET = "summaryCards"

/** What the summary can show under the budget itself. The names are stored, so don't change them. */
enum class SummaryCard(@StringRes val title: Int) {
    PACE(R.string.card_pace),
    NO_SPEND(R.string.card_no_spend),
    HABITS(R.string.card_habits),
    TAGS_LAST_TIME(R.string.card_tags_last_time),
    GROUPS(R.string.groups),
    PARTS_OF_DAY(R.string.card_parts_of_day),
    LIMITS(R.string.your_limits),
    SMALLEST_AND_BIGGEST(R.string.card_smallest_and_biggest),
    COUNT(R.string.card_count),
    DAYS(R.string.card_days),
    CHART(R.string.card_chart),
}

data class PickedCard(val card: SummaryCard, val isShown: Boolean = true)

/** In the order the summary always had. */
val ALL_CARDS = SummaryCard.entries.map { PickedCard(it) }

/** Like PACE,-HABITS,CHART. The ones with a minus aren't shown. */
fun writeCards(cards: List<PickedCard>): String =
    cards.joinToString(",") { (if (it.isShown) "" else "-") + it.card.name }

/** A card from a later version isn't known here, and one that's new since then comes at the end. */
fun readCards(text: String?): List<PickedCard> {
    val picked = text.orEmpty().split(",").mapNotNull { name ->
        SummaryCard.entries.find { it.name == name.removePrefix("-") }?.let { PickedCard(it, !name.startsWith("-")) }
    }.distinctBy { it.card }

    return picked + ALL_CARDS.filter { card -> picked.none { it.card == card.card } }
}

fun List<PickedCard>.moved(card: SummaryCard, by: Int): List<PickedCard> {
    val from = indexOfFirst { it.card == card }
    val to = (from + by).coerceIn(indices)

    return toMutableList().apply { add(to, removeAt(from)) }
}

/** Which cards the summary has, and in what order. */
@Composable
fun SummaryCardsSheet(appViewModel: AppViewModel = hiltViewModel()) {
    val cards by appViewModel.summaryCards.observeAsState(ALL_CARDS)

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
        ) {
            Text(
                text = stringResource(R.string.summary_cards),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Text(
                text = stringResource(R.string.summary_cards_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            cards.forEachIndexed { index, picked ->
                val name = stringResource(picked.card.title)

                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = picked.isShown,
                        onCheckedChange = { isShown ->
                            appViewModel.setSummaryCards(
                                cards.map { if (it.card == picked.card) it.copy(isShown = isShown) else it }
                            )
                        },
                    )
                    Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Arrow(R.string.move_up, name, rotation = 180f, isEnabled = index > 0) {
                        appViewModel.setSummaryCards(cards.moved(picked.card, by = -1))
                    }
                    Arrow(R.string.move_down, name, rotation = 0f, isEnabled = index < cards.lastIndex) {
                        appViewModel.setSummaryCards(cards.moved(picked.card, by = 1))
                    }
                }
            }
            if (cards != ALL_CARDS) TextButton(
                onClick = { appViewModel.setSummaryCards(ALL_CARDS) },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) { Text(stringResource(R.string.summary_cards_reset)) }
        }
    }
}

@Composable
private fun Arrow(@StringRes description: Int, name: String, rotation: Float, isEnabled: Boolean, onClick: () -> Unit) =
    IconButton(onClick = onClick, enabled = isEnabled) {
        Icon(
            painter = painterResource(R.drawable.ic_arrow_down),
            contentDescription = stringResource(description, name),
            modifier = Modifier.rotate(rotation),
        )
    }
