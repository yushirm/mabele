package com.danilkinkin.buckwheat.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.util.toLocalDate
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** [daysLeft] are the days that can still be one. Today too, as long as nothing was spent. */
data class NoSpendDays(val target: Int, val done: Int, val daysLeft: Int) {
    val isReached get() = done >= target
    val canStillMakeIt get() = done + daysLeft >= target
}

/** Today only counts when it's over. Leave out spends that were refunded completely. */
fun noSpendDays(
    target: Int,
    spends: List<Transaction>,
    start: LocalDate,
    lastDay: LocalDate,
    today: LocalDate,
): NoSpendDays {
    val withSpends = spends.map { it.date.toLocalDate() }.toSet()
    val over = (0 until ChronoUnit.DAYS.between(start, minOf(today, lastDay.plusDays(1)))).map { start.plusDays(it) }
    val toCome = ChronoUnit.DAYS.between(today, lastDay).toInt() + if (today in withSpends) 0 else 1

    return NoSpendDays(target, over.count { it !in withSpends }, toCome.coerceAtLeast(0))
}

@Composable
fun NoSpendCard(days: NoSpendDays, modifier: Modifier = Modifier) =
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.no_spend), style = MaterialTheme.typography.labelMedium)
            Text(
                text = stringResource(R.string.no_spend_done, days.done, days.target),
                style = MaterialTheme.typography.titleLarge,
            )
            LinearProgressIndicator(
                progress = { (days.done.toFloat() / days.target).coerceAtMost(1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = when {
                    days.isReached -> stringResource(R.string.no_spend_reached)
                    days.canStillMakeIt ->
                        pluralStringResource(R.plurals.no_spend_to_go, days.daysLeft, days.daysLeft)
                    else -> stringResource(R.string.no_spend_too_late)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
