package com.danilkinkin.buckwheat.bills

import com.danilkinkin.buckwheat.data.entities.Transaction
import com.danilkinkin.buckwheat.data.entities.TransactionType
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

enum class HowOften { ONCE, WEEK, MONTH, YEAR }

/** Something that goes off by itself, like rent or a subscription. The name is what tells them apart. */
data class Bill(
    val name: String,
    val amount: BigDecimal,
    val first: LocalDate,
    val howOften: HowOften,
    /** What it cost before. Null when it never changed. */
    val was: Was? = null,
    /** How many times it goes off in all, like instalments. Null when it never stops. */
    val times: Int? = null,
) {
    data class Was(val amount: BigDecimal, val until: LocalDate)

    /** Remembers what [old] cost. Changed twice on one day is a typo that was put right. */
    fun after(old: Bill, today: LocalDate): Bill {
        // A month next to a year says nothing
        if (howOften != old.howOften) return copy(was = null)
        if (amount.compareTo(old.amount) == 0) return copy(was = old.was)

        val before = old.was?.takeIf { it.until == today } ?: Was(old.amount, today)

        return copy(was = before.takeIf { it.amount.compareTo(amount) != 0 })
    }

    /** Counted from the first one, so a bill on the 31st goes back to the 31st after February. */
    private val dates: Sequence<LocalDate>
        get() = if (howOften == HowOften.ONCE) sequenceOf(first) else generateSequence(0L) { it + 1 }.map {
            when (howOften) {
                HowOften.WEEK -> first.plusWeeks(it)
                HowOften.MONTH -> first.plusMonths(it)
                else -> first.plusYears(it)
            }
        }.let { all -> if (times == null) all else all.take(times) }

    /** Every time it goes off in these days, both included. */
    fun between(from: LocalDate, to: LocalDate): List<LocalDate> =
        dates.takeWhile { it <= to }.filter { it >= from }.toList()

    /** Null when it went off for the last time. */
    fun next(from: LocalDate): LocalDate? = dates.firstOrNull { it >= from }

    /** How many times it still goes off. Null when it never stops. */
    fun timesLeft(from: LocalDate): Int? = times?.let { dates.count { it >= from } }
}

/** What they come to in an average month. One that goes off once isn't part of any. */
fun List<Bill>.perMonth(): BigDecimal = fold(BigDecimal.ZERO) { sum, it ->
    // Times a year
    sum + it.amount * when (it.howOften) {
        HowOften.ONCE -> 0
        HowOften.WEEK -> 52
        HowOften.MONTH -> 12
        HowOften.YEAR -> 1
    }.toBigDecimal()
}.divide(BigDecimal(12), 0, RoundingMode.HALF_EVEN)

/** What has to be set aside for these days, in the order it goes off. */
fun List<Bill>.toSetAside(from: LocalDate, to: LocalDate): List<Transaction> = flatMap { bill ->
    bill.between(from, to).map { Transaction(TransactionType.BILL, bill.amount, it.toDate(), bill.name) }
}.sortedBy { it.date }

data class BillChanges(val add: List<Transaction>, val drop: List<Transaction>)

/** What changes when a budget that was to end on [from] ends on [to]. */
fun billsForNewLastDay(bills: List<Bill>, setAside: List<Transaction>, from: LocalDate, to: LocalDate) = BillChanges(
    add = bills.toSetAside(from.plusDays(1), to),
    drop = setAside.filter { it.date.toLocalDate() > to },
)

fun List<Transaction>.total(): BigDecimal = fold(BigDecimal.ZERO) { sum, it -> sum + it.value }

/** Today's too. By the time it matters, that one is gone. */
fun List<Transaction>.wentOff(today: LocalDate) = filter { it.date.toLocalDate() <= today }

/**
 * What's left of a budget, the way it's shown. Bills are taken off when a budget starts, and a bank does that
 * on the day itself. With [onTheDay] it looks like the bank. What can be spent a day is the same either way.
 */
fun leftToShow(left: BigDecimal, setAside: List<Transaction>, today: LocalDate, onTheDay: Boolean): BigDecimal =
    if (onTheDay) left + setAside.stillToGoOff(today) else left

/** From tomorrow on. On its own day a bill has come off. */
fun List<Transaction>.stillToGoOff(today: LocalDate): BigDecimal =
    filter { it.type == TransactionType.BILL && it.date.toLocalDate() > today }.total()

/** Null when there's nothing to keep. */
fun writeBills(bills: List<Bill>): String? = if (bills.isEmpty()) null else JSONArray(
    bills.map {
        JSONObject()
            .put("name", it.name)
            .put("amount", it.amount.toPlainString())
            .put("first", it.first.toString())
            .put("howOften", it.howOften.name)
            .putOpt("was", it.was?.amount?.toPlainString())
            .putOpt("until", it.was?.until?.toString())
            .putOpt("times", it.times)
    }
).toString()

/** Fails on anything else than a list of bills. */
fun readBills(text: String?): List<Bill> {
    val json = JSONArray(text ?: return emptyList())

    return (0 until json.length()).map { json.getJSONObject(it) }.map {
        Bill(
            name = it.getString("name"),
            amount = it.getString("amount").toBigDecimal().also { amount -> require(amount.signum() > 0) },
            first = LocalDate.parse(it.getString("first")),
            howOften = HowOften.valueOf(it.getString("howOften")),
            was = if (!it.has("was")) null else {
                Bill.Was(it.getString("was").toBigDecimal(), LocalDate.parse(it.getString("until")))
            },
            times = if (!it.has("times")) null else it.getInt("times").also { times -> require(times > 0) },
        )
    }
}
