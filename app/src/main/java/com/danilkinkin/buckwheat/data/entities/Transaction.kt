package com.danilkinkin.buckwheat.data.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.math.BigDecimal
import java.util.*

enum class TransactionType {
    SET_DAILY_BUDGET,
    INCOME,
    SPENT,

    /** A change to the budget after it started. Negative when money was taken out. */
    TOP_UP,

    /** New money logged during the budget. Raises the budget, and never counts as spending. */
    MONEY_IN
}

@Entity(tableName = "transactions")
data class Transaction(
    @ColumnInfo(name = "type")
    val type: TransactionType,

    @ColumnInfo(name = "value")
    val value: BigDecimal,

    @ColumnInfo(name = "date")
    val date: Date,

    @ColumnInfo(name = "comment", defaultValue = "")
    val comment: String = "",

    /** The closed budget this belongs to, or null for the current one. */
    @ColumnInfo(name = "periodId")
    val periodId: Int? = null,
) {
    @PrimaryKey(autoGenerate = true) var uid: Int = 0
}