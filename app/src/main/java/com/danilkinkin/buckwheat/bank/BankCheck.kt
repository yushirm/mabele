package com.danilkinkin.buckwheat.bank

import com.danilkinkin.buckwheat.bills.total
import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate

/** What's in the account besides this budget. */
data class BankAccount(
    /** Negative when a part of the budget is somewhere else, like in your wallet. */
    val notCounted: BigDecimal = BigDecimal.ZERO,
    val withGoals: Boolean = false,
) {
    /** Null when there's nothing to keep. */
    fun write(): String? = if (notCounted.signum() == 0 && !withGoals) null else
        JSONObject().put("notCounted", notCounted.toPlainString()).put("withGoals", withGoals).toString()

    companion object {
        fun read(text: String?): BankAccount = JSONObject(text ?: return BankAccount()).let {
            BankAccount(it.getString("notCounted").toBigDecimal(), it.getBoolean("withGoals"))
        }
    }
}

/** What should be in the account, and where that comes from. */
data class BankCheck(
    val left: BigDecimal,
    /** Set aside, but the bank doesn't know about it yet. */
    val billsToCome: BigDecimal,
    val keptBack: BigDecimal,
    /** Zero when that money is in another account. */
    val goals: BigDecimal,
    val notCounted: BigDecimal,
) {
    val expected: BigDecimal = left + billsToCome + keptBack + goals + notCounted

    /** Positive when the bank has more than the app thinks. */
    fun difference(atTheBank: BigDecimal): BigDecimal = atTheBank - expected

    /** Cents come from rounding, and aren't worth looking for. */
    fun matches(atTheBank: BigDecimal): Boolean = difference(atTheBank).abs() < BigDecimal.ONE
}

/**
 * Bills of today still count as to come, because nobody knows at what time they go off.
 * What was put in a goal by hand isn't a bill: that money moved when it was logged.
 */
fun billsToCome(setAside: List<Transaction>, today: LocalDate): BigDecimal = setAside
    .filter { it.date.toLocalDate() >= today && it.date == it.date.toLocalDate().toDate() }
    .total()
