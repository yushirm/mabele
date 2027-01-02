package com.danilkinkin.buckwheat.analytics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.data.entities.withoutFullRefunds
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

const val LASTS_SHEET = "lasts"

/** Three times gives two lengths to compare. */
private const val ENOUGH_TIMES = 3

/** Something like electricity, petrol or dog food: [days] on average, and [next] is when it will be empty. */
data class Lasts(val tag: String, val days: Int, val perDay: BigDecimal, val next: LocalDate)

/**
 * How long things last, from the days they were bought again. The last time isn't used up yet, so what it cost
 * isn't counted. Leaves out what's bought about every day, like lunch, and what stopped a long time ago.
 */
fun lasts(spends: List<Transaction>, today: LocalDate): List<Lasts> = spends
    .filter { it.type == TransactionType.SPENT && it.comment.isNotBlank() }
    .withoutFullRefunds()
    .groupBy { it.comment.trim().lowercase() }
    .values
    .mapNotNull { same ->
        val byDay = same.groupBy { it.date.toLocalDate() }.toSortedMap()
        if (byDay.size < ENOUGH_TIMES) return@mapNotNull null

        val (first, last) = byDay.firstKey() to byDay.lastKey()
        val between = ChronoUnit.DAYS.between(first, last)
        val days = between.toBigDecimal().divide((byDay.size - 1).toBigDecimal(), 0, RoundingMode.HALF_EVEN).toInt()
        val usedUp = byDay.filterKeys { it != last }.values.flatten().total()

        if (days < 3 || last.plusDays(days * 3L) < today) null else Lasts(
            tag = same.maxBy { it.date }.comment.trim(),
            days = days,
            perDay = usedUp.divide(between.toBigDecimal(), 2, RoundingMode.HALF_EVEN),
            next = last.plusDays(days.toLong()),
        )
    }
    .sortedBy { it.next }

@Composable
fun LastsSheet(spendsViewModel: SpendsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val today = dayNow()
    val spends by spendsViewModel.spends.observeAsState(emptyList())
    val closed by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val lasts = remember(spends, closed, currency, today) {
        lasts(closed.filter { it.currency == currency }.flatMap { it.spends } + spends, today)
    }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
        ) {
            Text(
                text = stringResource(R.string.lasts),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(24.dp),
            )
            Text(
                text = stringResource(if (lasts.isEmpty()) R.string.lasts_none else R.string.lasts_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            lasts.forEach {
                ButtonRow(
                    text = it.tag,
                    description = pluralStringResource(R.plurals.lasts_days, it.days, it.days) + "\n" + stringResource(
                        if (it.next < today) R.string.lasts_was else R.string.lasts_until,
                        prettyDate(it.next.toDate(), pattern = "EEE d MMM", simplifyIfToday = false),
                    ),
                    iconInset = false,
                    endCaption = stringResource(
                        R.string.lasts_per_day, numberFormat(context, it.perDay, currency).trim(),
                    ),
                    onClick = {},
                )
            }
        }
    }
}
