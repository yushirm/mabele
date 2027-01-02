package com.danilkinkin.buckwheat.swap

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toLocalDate
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Date

private const val KIND = "swap"

/** Raise this when an older app couldn't read the file correctly any more. */
private const val FORMAT = 1

/** What's in the other phone's file. */
data class SwapFile(val currency: String?, val spends: List<Transaction>)

class NotASwapFileException(cause: Throwable? = null) : Exception(cause)

/** What the other phone has and this one doesn't. */
data class Swap(
    val new: List<Transaction>,
    /** The one here, and what the other phone made of it. */
    val changed: List<Pair<Transaction, Transaction>>,
    /** Changed on both phones, so nobody can say which one is right. They stay as they are. */
    val differs: List<Pair<Transaction, Transaction>>,
    /** From before this budget, or from a day that isn't here yet. */
    val outside: Int,
) {
    val isEmpty get() = new.isEmpty() && changed.isEmpty()

    /** What it does to what's spent. */
    val difference: BigDecimal
        get() = (new + changed.map { it.second }).total() - changed.map { it.first }.total()
}

private fun List<Transaction>.total() = fold(BigDecimal.ZERO) { sum, it -> sum + it.value }

/** A spend as it is now. With another amount or tag it's another key, and the moment says it's the same spend. */
fun keyOf(spend: Transaction): String =
    "${spend.date.time}|${spend.value.stripTrailingZeros().toPlainString()}|${spend.comment.trim()}"

/** The days that the keys are about, to forget the old ones. */
fun List<String>.since(start: Date?): List<String> =
    filter { start == null || (it.substringBefore('|').toLongOrNull() ?: 0) >= start.time }

/**
 * Compares the other phone's spends with the ones here. Two spends are the same when they have the same
 * moment. [seen] are the keys that went from one phone to the other before, in either direction: what's in
 * there and gone here was deleted here, and what's changed since is newer.
 */
fun compare(
    theirs: List<Transaction>,
    mine: List<Transaction>,
    seen: Set<String>,
    start: LocalDate,
    today: LocalDate,
): Swap {
    val (inside, outside) = theirs.partition { it.date.toLocalDate() in start..today }
    val here = mine.groupBy { it.date }
    val new = mutableListOf<Transaction>()
    val changed = mutableListOf<Pair<Transaction, Transaction>>()
    val differs = mutableListOf<Pair<Transaction, Transaction>>()

    inside.groupBy { it.date }.forEach { (date, sameMoment) ->
        val left = here[date].orEmpty().toMutableList()
        // A list that was added at once can have more with the same moment
        val others = sameMoment.filter { spend ->
            val same = left.indexOfFirst { keyOf(it) == keyOf(spend) }
            if (same >= 0) left.removeAt(same)
            same < 0
        }

        others.forEach { spend ->
            val own = left.removeFirstOrNull()
            val wasHere = keyOf(spend) in seen

            when {
                // Deleted or changed here since
                wasHere -> if (own != null) left.add(own)
                own == null -> new += spend
                keyOf(own) in seen -> changed += own to spend
                else -> differs += own to spend
            }
        }
    }

    return Swap(new, changed, differs, outside.size)
}

fun writeSwap(file: SwapFile): String = JSONObject()
    .put("app", "mabele")
    .put("kind", KIND)
    .put("format", FORMAT)
    .putOpt("currency", file.currency)
    .put("spends", JSONArray(file.spends.map {
        JSONObject()
            .put("at", it.date.time)
            .put("value", it.value.toPlainString())
            .put("tag", it.comment)
            .put("note", it.note)
            .put("refunded", it.refunded.toPlainString())
            .put("isSpread", it.isSpread)
    }))
    .toString()

fun readSwap(text: String): SwapFile = try {
    val json = JSONObject(text)
    require(json.getString("app") == "mabele" && json.getString("kind") == KIND && json.getInt("format") <= FORMAT)
    val spends = json.getJSONArray("spends")

    SwapFile(
        currency = if (json.has("currency")) json.getString("currency") else null,
        spends = (0 until spends.length()).map { spends.getJSONObject(it) }.map {
            Transaction(
                type = TransactionType.SPENT,
                value = it.getString("value").toBigDecimal().also { value -> require(value.signum() >= 0) },
                date = Date(it.getLong("at")),
                comment = it.getString("tag"),
                refunded = it.getString("refunded").toBigDecimal().also { value -> require(value.signum() >= 0) },
                isSpread = it.getBoolean("isSpread"),
                note = it.getString("note"),
            )
        },
    )
} catch (e: Exception) {
    throw NotASwapFileException(e)
}
