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
    MONEY_IN,

    /**
     * Money set aside for a bill, dated on the day it goes off. Counts as spent from the start, also
     * when that day is still to come. The comment is the name of the bill.
     */
    BILL,

    /** Kept back for surprises. Counts as spent until it's used, and is given back when the budget ends. */
    KEPT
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

    /** What came back for this spend. [value] is what's left of it, so it was value + refunded. */
    @ColumnInfo(name = "refunded", defaultValue = "0")
    val refunded: BigDecimal = BigDecimal.ZERO,

    /** It comes off every day left instead of off the day it was bought. */
    @ColumnInfo(name = "isSpread", defaultValue = "0")
    val isSpread: Boolean = false,

    /** Anything there is to say that isn't a tag. */
    @ColumnInfo(name = "note", defaultValue = "")
    val note: String = "",

    /** The name of the file with a photo of the slip. See SlipPhotos. */
    @ColumnInfo(name = "photo")
    val photo: String? = null,
) {
    @PrimaryKey(autoGenerate = true) var uid: Int = 0
}

/** Leaves out spends that were refunded completely, because they cost nothing in the end. */
fun List<Transaction>.withoutFullRefunds() = filter { it.value.signum() != 0 }
