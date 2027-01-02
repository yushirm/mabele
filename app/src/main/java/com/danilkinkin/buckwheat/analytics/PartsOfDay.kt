package com.danilkinkin.buckwheat.analytics

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.util.toLocalDateTime
import java.math.BigDecimal
import java.math.RoundingMode

/** With fewer, one late dinner makes you a night spender. */
private const val ENOUGH_SPENDS = 10

enum class PartOfDay(@StringRes val label: Int, private val from: Int, private val until: Int) {
    MORNING(R.string.morning, 5, 12),
    AFTERNOON(R.string.afternoon, 12, 17),
    EVENING(R.string.evening, 17, 22),
    NIGHT(R.string.night, 22, 29);

    companion object {
        /** The night goes on until five, so those hours count as 24 and up. */
        fun at(hour: Int) = entries.first { (if (hour < 5) hour + 24 else hour) in it.from until it.until }
    }
}

/** How much of the money went in each part of the day, in whole percents. Empty when it's too early to tell. */
fun partsOfDay(spends: List<Transaction>): Map<PartOfDay, Int> {
    val known = spends
        .filter { it.value.signum() > 0 }
        .map { it.date.toLocalDateTime() to it }
        // Spends from a list have no time, and were given noon. See AiViewModel.timeOn.
        .filter { (time, _) -> !(time.hour == 12 && time.minute == 0) }
    if (known.size < ENOUGH_SPENDS) return emptyMap()

    val total = known.map { it.second }.total()

    return PartOfDay.entries.associateWith { part ->
        (known.filter { PartOfDay.at(it.first.hour) == part }.map { it.second }.total() * BigDecimal(100))
            .divide(total, 0, RoundingMode.HALF_EVEN).toInt()
    }
}

@Composable
fun PartsOfDayCard(parts: Map<PartOfDay, Int>, modifier: Modifier = Modifier) = BarsCard(
    title = stringResource(R.string.parts_of_day),
    bars = parts.map { (part, percent) -> Bar(stringResource(part.label), "$percent%", percent / 100f) },
    modifier = modifier,
)
