package com.danilkinkin.buckwheat.wallet

import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.TextRow
import com.danilkinkin.buckwheat.data.DayShares
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.util.dayNow
import com.danilkinkin.buckwheat.util.numberFormat
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

@Composable
fun Total(
    budget: BigDecimal,
    topUp: BigDecimal,
    days: Int,
    currency: ExtendCurrency,
    /** Already off [budget]. */
    forBills: BigDecimal = BigDecimal.ZERO,
    /** Already off [budget] too. */
    keptBack: BigDecimal = BigDecimal.ZERO,
    shares: DayShares = DayShares(),
    lastDay: LocalDate = dayNow(),
) {
    val context = LocalContext.current
    val textColor = LocalContentColor.current

    Column {
        if (budget > BigDecimal.ZERO && days > 0) {
            Spacer(modifier = Modifier.height(16.dp))
            if (topUp.signum() != 0) {
                Text(
                    text = stringResource(
                        if (topUp.signum() > 0) R.string.adding_top_up else R.string.taking_out,
                        numberFormat(context, topUp.abs(), currency).trim(),
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 64.dp, end = 16.dp)
                )
                Spacer(Modifier.height(8.dp))
            }
            if (keptBack.signum() > 0) {
                Text(
                    text = stringResource(R.string.kept_back, numberFormat(context, keptBack, currency).trim()),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 64.dp, end = 16.dp)
                )
                Spacer(Modifier.height(8.dp))
            }
            if (forBills.signum() > 0) {
                Text(
                    text = stringResource(
                        R.string.set_aside_for_bills,
                        numberFormat(context, forBills, currency).trim(),
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 64.dp, end = 16.dp)
                )
                Spacer(Modifier.height(8.dp))
            }
            Text(
                text = stringResource(R.string.total_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 64.dp, end = 16.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (shares.isEven) stringResource(
                    R.string.per_day,
                    numberFormat(
                        context,
                        (budget / days.toBigDecimal()).setScale(0, RoundingMode.FLOOR),
                        currency,
                    ),
                ) else {
                    val weekday = budget.divide(
                        shares.between(dayNow(), lastDay).coerceAtLeast(BigDecimal.ONE), 4, RoundingMode.HALF_EVEN,
                    )
                    fun money(amount: BigDecimal) =
                        numberFormat(context, amount.setScale(0, RoundingMode.FLOOR), currency).trim()

                    stringResource(R.string.per_day_weekend, money(weekday), money(weekday * shares.weekend))
                },
                color = textColor.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = 64.dp, end = 16.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
        } else {
            var description = ""
            if (budget <= BigDecimal.ZERO) {
                description += "- " + if ((forBills + keptBack).signum() > 0) {
                    stringResource(
                        R.string.bills_cost_more, numberFormat(context, forBills + keptBack, currency).trim(),
                    )
                } else {
                    stringResource(id = R.string.budget_must_greater_zero)
                } + "\n"
            }
            if (days <= 0) {
                description += "- " + stringResource(id = R.string.days_must_greater_zero) + "\n"
            }

            TextRow(
                icon = painterResource(R.drawable.ic_info),
                text = stringResource(id = R.string.unable_calc_budget),
                description = description
            )
        }
    }
}