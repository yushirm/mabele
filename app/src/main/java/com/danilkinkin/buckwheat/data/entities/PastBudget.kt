package com.danilkinkin.buckwheat.data.entities

import androidx.room.Embedded
import androidx.room.Relation
import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.ExtendCurrency
import java.math.BigDecimal
import java.util.Date

val HISTORY_TYPES = listOf(TransactionType.SPENT, TransactionType.MONEY_IN)
val TOP_UP_TYPES = listOf(TransactionType.TOP_UP, TransactionType.MONEY_IN)

/** A closed budget with everything that happened in it. */
data class PastBudget(
    @Embedded
    val period: BudgetPeriod,

    @Relation(parentColumn = "uid", entityColumn = "periodId")
    val transactions: List<Transaction>,
) {
    val transactionsByDate: List<Transaction>
        get() = transactions.sortedBy { it.date }

    val spends: List<Transaction>
        get() = transactionsByDate.filter { it.type == TransactionType.SPENT }

    /** Spends and money in, as listed in the history. */
    val history: List<Transaction>
        get() = transactionsByDate.filter { it.type in HISTORY_TYPES }

    /** Everything that changed the budget after it started. */
    val topUps: List<Transaction>
        get() = transactionsByDate.filter { it.type in TOP_UP_TYPES }

    val bills: List<Transaction>
        get() = transactionsByDate.filter { it.type == TransactionType.BILL }

    /** Bills included. */
    val spent: BigDecimal
        get() = spends.total() + bills.total()

    /** There was no budget, only what was spent. */
    val isJustTracked: Boolean
        get() = transactions.any { it.type == TransactionType.INCOME && it.value.signum() == 0 } &&
                transactions.none { it.type == TransactionType.TOP_UP }

    /** The day it really ended, which is earlier than planned if it was finished early. */
    val endDate: Date
        get() = period.actualFinishDate ?: period.finishDate

    val currency: ExtendCurrency
        get() = ExtendCurrency.getInstance(period.currency)
}
