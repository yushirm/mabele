package com.danilkinkin.buckwheat.history

import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.PastBudget
import com.danilkinkin.buckwheat.data.entities.Transaction

data class Found(val transaction: Transaction, val currency: ExtendCurrency)

/**
 * Spends and money in from the current and past budgets, newest first.
 * Matches any part of the tag, or the start of the amount: 49 finds 49.99.
 */
fun findSpends(
    query: String,
    current: List<Transaction>,
    currentCurrency: ExtendCurrency,
    pastBudgets: List<PastBudget>,
): List<Found> {
    val text = query.trim()
    val amount = text.replace(',', '.')

    if (text.isEmpty()) return emptyList()

    val everything = current.map { Found(it, currentCurrency) } +
            pastBudgets.flatMap { past -> past.history.map { Found(it, past.currency) } }

    return everything
        .filter {
            it.transaction.comment.contains(text, ignoreCase = true) ||
                    it.transaction.value.toPlainString().startsWith(amount)
        }
        .sortedByDescending { it.transaction.date }
}
