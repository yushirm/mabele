package com.danilkinkin.buckwheat.analytics

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.taglook.withEmoji
import com.danilkinkin.buckwheat.util.numberFormat
import java.math.BigDecimal
import java.math.RoundingMode

private const val MOST_TAGS = 6

data class TagNextTo(val tag: String, val now: BigDecimal, val before: BigDecimal)

/** Every tag of two budgets, the one that changed most first. Empty when one of them has no tags at all. */
fun tagsNextTo(now: List<Transaction>, before: List<Transaction>): List<TagNextTo> {
    fun List<Transaction>.byTag() = filter { it.comment.isNotBlank() && it.value.signum() != 0 }
        .groupBy { it.comment.trim().lowercase() }

    val nowByTag = now.byTag()
    val beforeByTag = before.byTag()
    if (nowByTag.isEmpty() || beforeByTag.isEmpty()) return emptyList()

    return (nowByTag.keys + beforeByTag.keys)
        .map {
            TagNextTo(
                tag = (nowByTag[it] ?: beforeByTag[it])!!.last().comment.trim(),
                now = nowByTag[it].orEmpty().total(),
                before = beforeByTag[it].orEmpty().total(),
            )
        }
        .sortedWith(compareByDescending<TagNextTo> { (it.now - it.before).abs() }.thenByDescending { it.now })
        .take(MOST_TAGS)
}

/** The budget right before the one that started on this one's first day, if it had the same currency. */
fun List<PastBudget>.before(budget: PastBudget): PastBudget? = this
    .filter { it.period.uid != budget.period.uid && it.period.startDate < budget.period.startDate }
    .maxByOrNull { it.period.startDate }
    ?.takeIf { it.currency == budget.currency }

@Composable
fun TagsNextToCard(
    title: Int,
    tags: List<TagNextTo>,
    currency: ExtendCurrency,
    modifier: Modifier = Modifier,
    onOpen: ((tag: String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val most = tags.maxOf { it.now.max(it.before) }
    fun money(amount: BigDecimal) =
        numberFormat(context, amount.setScale(0, RoundingMode.HALF_EVEN), currency).trim()

    BarsCard(
        title = stringResource(title),
        bars = tags.map {
            Bar(
                label = withEmoji(it.tag),
                value = stringResource(R.string.tag_was, money(it.now), money(it.before)),
                share = it.now.divide(most, 4, RoundingMode.HALF_EVEN).toFloat(),
                // Only from last time, and then there's nothing in it now
                onClick = onOpen?.takeIf { _ -> it.now.signum() > 0 }?.let { open -> { open(it.tag) } },
            )
        },
        modifier = modifier,
    )
}
