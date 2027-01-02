package com.danilkinkin.buckwheat.history

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.readList
import com.danilkinkin.buckwheat.util.writeList
import java.util.Date

private const val DAY = 24 * 60 * 60 * 1000L
private const val DAYS_KEPT = 30
private const val MOST_KEPT = 300

/** Something that was deleted, and the budget it was in. */
data class Binned(
    val transaction: Transaction,
    val removedAt: Date,
    /** When its budget started. That's how it finds its way back, also after that budget is over. */
    val budgetStart: Date,
) {
    fun daysLeft(now: Date): Int = DAYS_KEPT - ((now.time - removedAt.time) / DAY).toInt()
}

/** Without what's been in there for too long. */
fun List<Binned>.stillThere(now: Date): List<Binned> = filter { it.daysLeft(now) > 0 }.takeLast(MOST_KEPT)

fun List<Binned>.without(uids: Set<Int>): List<Binned> = filter { it.transaction.uid !in uids }

fun writeBin(bin: List<Binned>): String? = writeList(bin) {
    val row = it.transaction

    put("id", row.uid).put("type", row.type.name).put("value", row.value.toPlainString())
    put("refunded", row.refunded.toPlainString()).put("date", row.date.time).put("comment", row.comment)
    put("isSpread", row.isSpread).put("note", row.note).putOpt("photo", row.photo)
    put("removedAt", it.removedAt.time).put("budgetStart", it.budgetStart.time)
}

fun readBin(text: String?): List<Binned> = readList(text) {
    Binned(
        transaction = Transaction(
            type = TransactionType.valueOf(getString("type")),
            value = getString("value").toBigDecimal(),
            date = Date(getLong("date")),
            comment = getString("comment"),
            refunded = getString("refunded").toBigDecimal(),
            isSpread = getBoolean("isSpread"),
            note = getString("note"),
            photo = if (has("photo")) getString("photo") else null,
        ).also { it.uid = getInt("id") },
        removedAt = Date(getLong("removedAt")),
        budgetStart = Date(getLong("budgetStart")),
    )
}
