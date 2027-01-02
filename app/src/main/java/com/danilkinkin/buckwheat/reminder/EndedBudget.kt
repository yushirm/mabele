package com.danilkinkin.buckwheat.reminder

import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.ExtendCurrency
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import java.math.BigDecimal

/** A budget that's over, with everything that was logged in it. */
data class EndedBudget(val budget: BigDecimal, private val rows: List<Transaction>, val currency: ExtendCurrency) {
    private val spends get() = rows.filter { it.type == TransactionType.SPENT }

    /** Bills and savings included. What was kept back is just left. */
    val spent: BigDecimal get() = spends.total() + rows.filter { it.type == TransactionType.BILL }.total()

    /** Negative when it was too much. */
    val left: BigDecimal get() = budget - spent

    /** Where most of it went. */
    val topTag: String?
        get() = spends.filter { it.comment.isNotBlank() }
            .groupBy { it.comment.trim().lowercase() }
            .maxByOrNull { (_, same) -> same.total() }
            ?.value?.last()?.comment?.trim()
}
