package com.danilkinkin.buckwheat.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.analytics.nameOf
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.bills.toSetAside
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.SpendsViewModel
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.getWeek
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.util.prettyDate
import com.danilkinkin.buckwheat.util.prettyWeekDay
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth

const val CALENDAR_SHEET = "calendar"

/** As far as anyone knows what bills they'll have. */
private const val MONTHS_AHEAD = 11L

/** Every month, whatever budgets it was in, with the bills that are still to come. */
@Composable
fun CalendarSheet(spendsViewModel: SpendsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val today = dayNow()
    val currency by spendsViewModel.currency.observeAsState(ExtendCurrency.none())
    val current by spendsViewModel.spends.observeAsState(emptyList())
    val setAside by spendsViewModel.setAside.observeAsState(emptyList())
    val topUps by spendsViewModel.topUps.observeAsState(emptyList())
    val pastBudgets by spendsViewModel.pastBudgets.observeAsState(emptyList())
    val bills by spendsViewModel.bills.observeAsState(emptyList())
    val finish by spendsViewModel.finishPeriodDate.observeAsState()
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var pickedText by rememberSaveable { mutableStateOf<String?>(today.toString()) }
    val month = YearMonth.parse(monthText)

    fun money(amount: BigDecimal) = numberFormat(context, amount, currency).trim()
    fun whole(amount: BigDecimal) = money(amount.setScale(0, RoundingMode.HALF_EVEN))

    val past = pastBudgets.filter { it.currency == currency }
    val spends = remember(current, past) { (past.flatMap { it.spends } + current).filter { it.value.signum() > 0 } }
    val days = remember(month, spends, setAside, topUps, past, bills, finish) {
        // What's set aside already is in this budget. After it, there are only plans.
        val after = maxOf(month.atDay(1), today, (finish?.toLocalDate() ?: today).plusDays(1))

        calendarOf(
            month = month,
            spends = spends,
            bills = past.flatMap { it.bills } + setAside + bills.toSetAside(after, month.atEndOfMonth()),
            moneyIn = (past.flatMap { it.topUps } + topUps).filter { it.type == TransactionType.MONEY_IN },
        )
    }
    val first = remember(spends) {
        spends.minOfOrNull { YearMonth.from(it.date.toLocalDate()) } ?: YearMonth.from(today)
    }
    val picked = days.find { it.date.toString() == pickedText }

    fun goTo(other: YearMonth) {
        monthText = other.toString()
        pickedText = today.toString()
    }

    Surface(Modifier.padding(top = LocalBottomSheetScrollState.current.topPadding)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 16.dp, bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { goTo(month.minusMonths(1)) }, enabled = month > first) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_right),
                        contentDescription = stringResource(R.string.calendar_before),
                        modifier = Modifier.rotate(180f),
                    )
                }
                Text(
                    text = nameOf(month),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { goTo(month.plusMonths(1)) },
                    enabled = month < YearMonth.from(today).plusMonths(MONTHS_AHEAD),
                ) {
                    Icon(painterResource(R.drawable.ic_arrow_right), stringResource(R.string.calendar_after))
                }
            }
            Text(
                text = stringResource(R.string.calendar_spent, whole(days.fold(BigDecimal.ZERO) { sum, it -> sum + it.spent })),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            sameMonthLastYear(month, spends, today)?.let {
                Text(
                    text = if (it.upTo == null) {
                        stringResource(R.string.calendar_last_year, whole(it.before), nameOf(month.minusYears(1)))
                    } else {
                        stringResource(
                            R.string.calendar_last_year_up_to, whole(it.before),
                            prettyDate(month.minusYears(1).atDay(it.upTo).toDate(), pattern = "d MMMM yyyy", simplifyIfToday = false),
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }

            val week = getWeek()
            Row {
                week.forEach {
                    Text(
                        text = prettyWeekDay(it),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val most = days.maxOf { it.spent }
            val empty = List<CalendarDay?>(week.indexOf(days.first().date.dayOfWeek)) { null }
            (empty + days).chunked(7).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (row + List(7 - row.size) { null }).forEach { day ->
                        if (day == null) Box(Modifier.weight(1f)) else DayCell(
                            day = day,
                            share = if (most.signum() == 0) 0f else
                                day.spent.divide(most, 2, RoundingMode.HALF_EVEN).toFloat(),
                            isToday = day.date == today,
                            isPicked = day == picked,
                            about = about(day, ::money),
                            onPick = { pickedText = day.date.toString() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (picked != null) DayDetails(picked, ::money)
        }
    }
}

@Composable
private fun about(day: CalendarDay, money: (BigDecimal) -> String): String = listOfNotNull(
    prettyDate(day.date.toDate(), pattern = "d MMMM", simplifyIfToday = false),
    if (day.spent.signum() > 0) stringResource(R.string.calendar_spent, money(day.spent)) else null,
    if (day.bills.isNotEmpty()) stringResource(R.string.bills) else null,
    if (day.moneyIn.isNotEmpty()) stringResource(R.string.money_in) else null,
).joinToString(", ")

@Composable
private fun DayCell(
    day: CalendarDay,
    share: Float,
    isToday: Boolean,
    isPicked: Boolean,
    about: String,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val base = MaterialTheme.colorScheme.surfaceVariant

    Surface(
        onClick = onPick,
        shape = RoundedCornerShape(10.dp),
        // Even a small amount has to look different from nothing
        color = if (share == 0f) base.copy(alpha = 0.4f) else
            MaterialTheme.colorScheme.primary.copy(alpha = 0.15f + 0.45f * share).compositeOver(base),
        border = if (isPicked) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier
            .aspectRatio(1f)
            .clearAndSetSemantics {
                contentDescription = about
                onClick { onPick(); true }
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = day.date.dayOfMonth.toString(),
                style = if (isToday) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
            ) {
                if (day.bills.isNotEmpty()) Dot(MaterialTheme.colorScheme.error)
                if (day.moneyIn.isNotEmpty()) Dot(MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

@Composable
private fun Dot(color: androidx.compose.ui.graphics.Color) =
    Surface(color = color, shape = CircleShape, modifier = Modifier.size(5.dp)) {}

@Composable
private fun DayDetails(day: CalendarDay, money: (BigDecimal) -> String) = Column(
    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    @Composable
    fun Part(title: Int, rows: List<Transaction>) {
        if (rows.isEmpty()) return

        Text(stringResource(title), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
        rows.forEach {
            Row {
                Text(
                    text = it.comment.trim().ifEmpty { stringResource(R.string.without_tag) },
                    modifier = Modifier.weight(1f),
                )
                Text(money(it.value))
            }
        }
    }

    Text(
        text = prettyDate(day.date.toDate(), pattern = "EEEE d MMMM", simplifyIfToday = false),
        style = MaterialTheme.typography.titleMedium,
    )
    if (day.isEmpty) Text(stringResource(R.string.calendar_nothing), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Part(R.string.calendar_spends, day.spends)
    Part(R.string.calendar_bills, day.bills)
    Part(R.string.money_in, day.moneyIn.filter { it.type == TransactionType.MONEY_IN })
}
