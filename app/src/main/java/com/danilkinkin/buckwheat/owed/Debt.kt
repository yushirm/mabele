package com.danilkinkin.buckwheat.owed

import com.danilkinkin.buckwheat.util.readList
import com.danilkinkin.buckwheat.util.writeList
import java.math.BigDecimal
import java.time.LocalDate

/** Money between you and someone else. Only a list: the budget changes when it's paid back. */
data class Debt(
    val person: String,
    val amount: BigDecimal,
    /** You have to pay it back. Otherwise they do. */
    val isMine: Boolean,
    val reason: String = "",
    val since: LocalDate,
)

/** What's left after paying back [amount]. Null when that's nothing. */
fun Debt.minus(amount: BigDecimal): Debt? = copy(amount = this.amount - amount).takeIf { it.amount.signum() > 0 }

/** What undoes paying back: the debt as it was, what was left of it, and what was logged. */
data class PaidBack(val before: Debt, val after: Debt?, val logged: List<Int>)

fun writeDebts(debts: List<Debt>): String? = writeList(debts) {
    put("person", it.person).put("amount", it.amount.toPlainString()).put("isMine", it.isMine)
    put("reason", it.reason).put("since", it.since.toString())
}

fun readDebts(text: String?): List<Debt> = readList(text) {
    Debt(
        person = getString("person"),
        amount = getString("amount").toBigDecimal().also { require(it.signum() > 0) },
        isMine = getBoolean("isMine"),
        reason = getString("reason"),
        since = LocalDate.parse(getString("since")),
    )
}
