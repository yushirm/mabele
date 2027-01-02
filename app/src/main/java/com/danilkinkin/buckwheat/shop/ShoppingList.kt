package com.danilkinkin.buckwheat.shop

import com.danilkinkin.buckwheat.util.readList
import com.danilkinkin.buckwheat.util.writeList
import java.math.BigDecimal
import java.time.LocalDate

/** Enough for everything in the house, and not so much that it gets slow. */
private const val MOST_PRICES = 500

/** What something cost the last time it was paid for. */
data class KnownPrice(val name: String, val price: BigDecimal, val date: LocalDate)

/** Milk and milk are the same. */
fun List<String>.withThing(name: String): List<String> =
    if (name.isBlank() || any { it.equals(name.trim(), ignoreCase = true) }) this else this + name.trim()

fun List<String>.withoutThing(name: String): List<String> = filter { !it.equals(name.trim(), ignoreCase = true) }

/** Null when it was never bought, or has no name. */
fun List<KnownPrice>.of(name: String): KnownPrice? = find { it.name.equals(name.trim(), ignoreCase = true) }

/** Remembers what's paid for now. The newest are kept when there are too many. */
fun List<KnownPrice>.after(items: List<BasketItem>, today: LocalDate): List<KnownPrice> {
    val bought = items.filter { it.name.isNotBlank() }
        .associateBy { it.name.trim().lowercase() }
        .map { (_, item) -> KnownPrice(item.name.trim(), item.price, today) }

    return (bought + filter { old -> bought.none { it.name.equals(old.name, ignoreCase = true) } }).take(MOST_PRICES)
}

fun writeThings(things: List<String>): String? = writeList(things) { put("name", it) }

fun readThings(text: String?): List<String> = readList(text) { getString("name") }

fun writePrices(prices: List<KnownPrice>): String? = writeList(prices) {
    put("name", it.name).put("price", it.price.toPlainString()).put("date", it.date.toString())
}

fun readPrices(text: String?): List<KnownPrice> = readList(text) {
    KnownPrice(getString("name"), getString("price").toBigDecimal(), LocalDate.parse(getString("date")))
}
