package com.danilkinkin.buckwheat.data.entities

import androidx.room.Embedded
import androidx.room.Relation
import com.danilkinkin.buckwheat.data.ExtendCurrency
import java.math.BigDecimal
import java.util.Date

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

    val topUps: List<Transaction>
        get() = transactionsByDate.filter { it.type == TransactionType.TOP_UP }

    val spent: BigDecimal
        get() = spends.fold(BigDecimal.ZERO) { total, spend -> total + spend.value }

    /** The day it really ended, which is earlier than planned if it was finished early. */
    val endDate: Date
        get() = period.actualFinishDate ?: period.finishDate

    val currency: ExtendCurrency
        get() = ExtendCurrency.getInstance(period.currency)
}
