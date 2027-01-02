package com.danilkinkin.buckwheat.buy

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Something to buy later. */
data class Wish(
    val name: String,
    val price: BigDecimal,
    /** When it was put on the list. Null for the ones from before this was kept. */
    val since: LocalDate? = null,
) {
    /** How many days it's been there, once that's long enough to ask again. */
    fun daysWaiting(today: LocalDate): Int? =
        since?.let { ChronoUnit.DAYS.between(it, today).toInt() }?.takeIf { it >= ASK_AGAIN_AFTER }
}

/** What's still wanted after a month wasn't a whim. */
private const val ASK_AGAIN_AFTER = 30

/** Null when there's nothing to keep. */
fun writeWishes(wishes: List<Wish>): String? = if (wishes.isEmpty()) null else JSONArray(
    wishes.map { JSONObject().put("name", it.name).put("price", it.price.toPlainString()).putOpt("since", it.since?.toString()) }
).toString()

/** Fails on anything else than a list of wishes. */
fun readWishes(text: String?): List<Wish> {
    val json = JSONArray(text ?: return emptyList())

    return (0 until json.length()).map { json.getJSONObject(it) }.map {
        Wish(
            name = it.getString("name"),
            price = it.getString("price").toBigDecimal().also { price -> require(price.signum() > 0) },
            since = if (it.has("since")) LocalDate.parse(it.getString("since")) else null,
        )
    }
}
