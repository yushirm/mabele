package com.danilkinkin.buckwheat.ai

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toLocalDate
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class Check {
    NEW,

    /** The same amount was logged some days before. Banks often take a while. */
    MAYBE_THERE,

    /** The same amount was logged on the same day. */
    THERE,
}

data class CheckedSpend(val spend: ListedSpend, val check: Check, val logged: Transaction? = null) {
    /** Money in starts off, because a salary is often what the budget was made from. */
    val isPicked get() = check == Check.NEW && !spend.isMoneyIn
}

private const val MOST_DAYS_LATE = 5L

/**
 * Looks for what's logged already, so the same list can be added twice without counting anything twice.
 * Each logged spend covers one in the list: two coffees in the list and one in the app means one is new.
 */
fun checkSpends(spends: List<ListedSpend>, history: List<Transaction>): List<CheckedSpend> {
    val left = history.toMutableList()

    fun take(spend: ListedSpend, days: LongRange): Transaction? = left
        .filter {
            val lateBy = ChronoUnit.DAYS.between(it.date.toLocalDate(), spend.date)

            lateBy in days && (it.type == TransactionType.MONEY_IN) == spend.isMoneyIn &&
                    // The bank shows what it cost, before anything came back
                    (it.value.compareTo(spend.amount) == 0 || (it.value + it.refunded).compareTo(spend.amount) == 0)
        }
        // The same tag first, and then the nearest day
        .minWithOrNull(
            compareBy<Transaction> { !it.comment.trim().equals(spend.tag, ignoreCase = true) }
                .thenBy { ChronoUnit.DAYS.between(it.date.toLocalDate(), spend.date) }
        )
        ?.also { left.remove(it) }

    val sorted = spends.sortedBy { it.date }
    // First all the sure ones, or a guess could take the spend of another line
    val sure = sorted.map { take(it, 0L..0L) }

    return sorted.mapIndexed { index, spend ->
        sure[index]?.let { return@mapIndexed CheckedSpend(spend, Check.THERE, it) }

        val maybe = take(spend, 1L..MOST_DAYS_LATE)

        CheckedSpend(spend, if (maybe == null) Check.NEW else Check.MAYBE_THERE, maybe)
    }
}

/** What fits in a budget that runs from [start], as far as it has got. */
fun List<ListedSpend>.within(start: LocalDate, today: LocalDate) = filter { it.date in start..today }
