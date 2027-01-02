package com.danilkinkin.buckwheat.history

import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toLocalDate
import java.math.BigDecimal
import java.time.YearMonth
import java.time.format.DateTimeFormatter

data class Found(val transaction: Transaction, val currency: ExtendCurrency)

private fun everything(
    current: List<Transaction>,
    currentCurrency: ExtendCurrency,
    pastBudgets: List<PastBudget>,
    month: YearMonth?,
): List<Found> = (current.map { Found(it, currentCurrency) } +
        pastBudgets.flatMap { past -> past.history.map { Found(it, past.currency) } })
    .filter { month == null || it.transaction.month == month }

private val Transaction.month get() = YearMonth.from(date.toLocalDate())

/** Every month with a spend in it, the newest first. */
fun monthsWithSpends(current: List<Transaction>, pastBudgets: List<PastBudget>): List<YearMonth> =
    (current + pastBudgets.flatMap { it.history })
        .filter { it.type == TransactionType.SPENT }
        .map { it.month }
        .distinct()
        .sortedDescending()

/**
 * Spends and money in from the current and past budgets, newest first.
 * Matches any part of the tag or the note, or the start of the amount: 49 finds 49.99.
 */
fun findSpends(
    query: String,
    current: List<Transaction>,
    currentCurrency: ExtendCurrency,
    pastBudgets: List<PastBudget>,
    month: YearMonth? = null,
): List<Found> {
    val text = query.trim()
    val amount = text.replace(',', '.')

    if (text.isEmpty()) return emptyList()

    return everything(current, currentCurrency, pastBudgets, month)
        .filter {
            it.transaction.comment.contains(text, ignoreCase = true) ||
                    it.transaction.note.contains(text, ignoreCase = true) ||
                    it.transaction.value.toPlainString().startsWith(amount)
        }
        .sortedByDescending { it.transaction.date }
}

/** To send to someone. [money] writes an amount the way the app does. */
fun foundAsText(found: List<Found>, title: String, money: (Found) -> String): String {
    val day = DateTimeFormatter.ofPattern("d MMM yyyy")

    return (listOf(title, "") + found.map {
        val sign = if (it.transaction.type == TransactionType.MONEY_IN) "+ " else ""

        listOf(it.transaction.date.toLocalDate().format(day), sign + money(it), it.transaction.comment.trim())
            .filter { part -> part.isNotEmpty() }
            .joinToString(", ")
    }).joinToString("\n")
}

/** Everything ever spent on one tag, in one currency. */
data class TagTotal(val tag: String, val currency: ExtendCurrency, val count: Int, val total: BigDecimal)

/** The tags from the current and past budgets, the most expensive first. */
fun tagTotals(
    current: List<Transaction>,
    currentCurrency: ExtendCurrency,
    pastBudgets: List<PastBudget>,
    month: YearMonth? = null,
): List<TagTotal> =
    everything(current, currentCurrency, pastBudgets, month)
        .filter { it.transaction.type == TransactionType.SPENT && it.transaction.comment.isNotBlank() }
        // Lunch and lunch are the same thing
        .groupBy { it.transaction.comment.trim().lowercase() to it.currency }
        .map { (_, spends) ->
            TagTotal(
                tag = spends.last().transaction.comment.trim(),
                currency = spends.first().currency,
                count = spends.size,
                total = spends.fold(BigDecimal.ZERO) { sum, it -> sum + it.transaction.value },
            )
        }
        .sortedWith(compareByDescending<TagTotal> { it.currency == currentCurrency }.thenByDescending { it.total })
