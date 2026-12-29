package com.danilkinkin.buckwheat.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.math.BigDecimal
import java.util.Date

/**
 * A budget that has been closed. The current budget has no row here: its figures are in
 * DataStore, and its transactions have no [Transaction.periodId].
 */
@Entity(tableName = "budget_periods")
data class BudgetPeriod(
    val amount: BigDecimal,
    val currency: String?,
    val startDate: Date,
    val finishDate: Date,

    /** Set only when the budget ended before [finishDate]. */
    val actualFinishDate: Date?,

    @PrimaryKey(autoGenerate = true)
    val uid: Int = 0,
)
