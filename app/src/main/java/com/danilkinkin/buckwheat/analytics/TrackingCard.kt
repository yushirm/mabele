package com.danilkinkin.buckwheat.analytics

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

/** What it came to a day, [until] included. */
fun averageADay(spent: BigDecimal, start: LocalDate, until: LocalDate): BigDecimal = spent.divide(
    (ChronoUnit.DAYS.between(start, until) + 1).coerceAtLeast(1).toBigDecimal(), 0, RoundingMode.HALF_EVEN,
)

/** In place of the budget, when there isn't one. */
@Composable
fun TrackingCard(
    /** With the bills that went off. */
    spent: BigDecimal,
    cameIn: BigDecimal,
    start: LocalDate,
    until: LocalDate,
    currency: ExtendCurrency,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()
    fun day(date: LocalDate) = date.toDate()

    StatCard(
        modifier = modifier.fillMaxWidth(),
        value = money(spent),
        label = stringResource(
            R.string.tracking_spent,
            prettyDate(day(start), pattern = "d MMM", simplifyIfToday = false),
            prettyDate(day(until), pattern = "d MMM", simplifyIfToday = false),
        ),
        valueFontSize = MaterialTheme.typography.headlineLarge.fontSize,
        content = {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.tracking_a_day, money(averageADay(spent, start, until))),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (cameIn.signum() > 0) Text(
                text = stringResource(R.string.tracking_came_in, money(cameIn)),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
    )
}
