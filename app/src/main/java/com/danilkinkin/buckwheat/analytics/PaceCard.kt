package com.danilkinkin.buckwheat.analytics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Finished days it takes. Before that, one big shop says more about the forecast than you do. */
private const val ENOUGH_DAYS = 3

/** Where the budget ends up if every day left costs as much as an average finished day. */
data class Pace(
    val perDay: BigDecimal,
    /** Negative when it won't last. */
    val leftAtTheEnd: BigDecimal,
    /** The first day there won't be enough. Null when it lasts. */
    val runsOut: LocalDate?,
)

/**
 * Null when it's too early to tell, or when there's nothing left to forecast. Today isn't part of the
 * average, because it isn't over. It counts as an average day, or as what's already spent if that's more.
 */
fun paceOf(
    budget: BigDecimal,
    spentBeforeToday: BigDecimal,
    spentToday: BigDecimal,
    start: LocalDate,
    finish: LocalDate,
    today: LocalDate,
): Pace? {
    val finishedDays = ChronoUnit.DAYS.between(start, today)

    if (finishedDays < ENOUGH_DAYS || today >= finish) return null
    if (spentBeforeToday.signum() <= 0 || spentBeforeToday + spentToday >= budget) return null

    // Many decimals, so rounding a day doesn't grow over the whole period
    val perDay = spentBeforeToday.divide(finishedDays.toBigDecimal(), 10, RoundingMode.DOWN)
    val leftAfterToday = budget - spentBeforeToday - perDay.max(spentToday)
    val leftAtTheEnd = (leftAfterToday - perDay * ChronoUnit.DAYS.between(today, finish).toBigDecimal())
        .setScale(2, RoundingMode.HALF_EVEN)

    return Pace(
        perDay = perDay.setScale(2, RoundingMode.HALF_EVEN),
        leftAtTheEnd = leftAtTheEnd,
        runsOut = when {
            leftAtTheEnd.signum() >= 0 -> null
            leftAfterToday.signum() < 0 -> today
            else -> today.plusDays(leftAfterToday.divide(perDay, 0, RoundingMode.FLOOR).toLong() + 1)
        },
    )
}

@Composable
fun PaceCard(pace: Pace, currency: ExtendCurrency, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    fun money(value: BigDecimal) =
        numberFormat(context, value.setScale(0, RoundingMode.HALF_EVEN), currency).trim()

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = if (pace.runsOut == null) {
            CardDefaults.cardColors()
        } else {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        },
    ) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            Text(
                text = stringResource(R.string.pace_title, money(pace.perDay)),
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                text = if (pace.runsOut == null) {
                    stringResource(R.string.pace_lasts, money(pace.leftAtTheEnd))
                } else {
                    stringResource(
                        R.string.pace_runs_out,
                        prettyDate(pace.runsOut.toDate(), pattern = "d MMMM", simplifyIfToday = false),
                    )
                },
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}
